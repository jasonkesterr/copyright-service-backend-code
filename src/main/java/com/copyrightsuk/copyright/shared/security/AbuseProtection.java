package com.copyrightsuk.copyright.shared.security;

import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.utility.Hashes;
import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.config.annotation.*;

@org.springframework.context.annotation.Configuration
public class AbuseProtection implements WebMvcConfigurer {
  private final JdbcTemplate db;
  private final int limit;

  public AbuseProtection(
      JdbcTemplate db, @Value("${copyright.security.requests-per-minute}") int limit) {
    if (limit < 1) throw new IllegalArgumentException("Invalid rate limit");
    this.db = db;
    this.limit = limit;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry
        .addInterceptor(
            new HandlerInterceptor() {
              @Override
              public boolean preHandle(
                  HttpServletRequest r, HttpServletResponse s, Object handler) {
                var principal = r.getUserPrincipal();
                var bucket =
                    Hashes.sha256(
                        (principal == null ? r.getRemoteAddr() : principal.getName())
                            + ":"
                            + r.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
                var hits =
                    db.queryForObject(
                        """
                        insert into rate_limit(bucket,started_at,hits) values (?,now(),1)
                        on conflict(bucket) do update set
                          hits=case when rate_limit.started_at<=now()-interval '60 seconds' then 1 else rate_limit.hits+1 end,
                          started_at=case when rate_limit.started_at<=now()-interval '60 seconds' then now() else rate_limit.started_at end
                        returning hits
                        """,
                        Integer.class,
                        bucket);
                if (hits > limit) {
                  s.setHeader("Retry-After", "60");
                  throw new ApiException(429, "RATE_LIMITED", "Try again later");
                }
                return true;
              }
            })
        .addPathPatterns(
            "/api/v1/auth/**",
            "/api/v1/public/verify/**",
            "/api/v1/account/privacy/**",
            "/api/v1/transfers/**",
            "/api/v1/registrations/*/duplicates/**",
            "/api/v1/uploads/**");
  }

  @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 3600000)
  public void purge() {
    db.update("delete from rate_limit where started_at<now()-interval '1 day'");
    db.update("delete from request_idempotency where created_at<now()-interval '24 hours'");
  }
}
