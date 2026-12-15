package com.copyrightsuk.copyright.shared.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingRequestWrapper;

@Component("copyrightRequestFilter")
@Order(-200)
public class RequestContextFilter extends OncePerRequestFilter {
  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String id = request.getHeader("X-Request-ID");
    if (id == null || !id.matches("[A-Za-z0-9._-]{1,80}"))
      id = java.util.UUID.randomUUID().toString();
    request.setAttribute("requestId", id);
    response.setHeader("X-Request-ID", id);
    response.setHeader("Cache-Control", "no-store");
    org.slf4j.MDC.put("requestId", id);
    try {
      if (request.getContentLengthLong() > 1048576) {
        SecurityConfiguration.write(
            response, 413, "REQUEST_TOO_LARGE", "Request body exceeds 1 MiB", request);
        return;
      }
      chain.doFilter(
          new ContentCachingRequestWrapper(request, 1048576) {
            @Override
            protected void handleContentOverflow(int limit) {
              throw new com.copyrightsuk.copyright.shared.exception.ApiException(
                  413, "REQUEST_TOO_LARGE", "Request body exceeds 1 MiB");
            }
          },
          response);
    } finally {
      org.slf4j.MDC.remove("requestId");
    }
  }
}
