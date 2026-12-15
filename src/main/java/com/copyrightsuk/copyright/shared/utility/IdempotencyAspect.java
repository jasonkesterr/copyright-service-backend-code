package com.copyrightsuk.copyright.shared.utility;

import com.copyrightsuk.copyright.shared.database.ModuleDatabases;
import com.copyrightsuk.copyright.shared.exception.ApiException;
import com.copyrightsuk.copyright.shared.security.Actor;
import java.util.*;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.*;
import org.springframework.web.util.ContentCachingRequestWrapper;
import tools.jackson.databind.ObjectMapper;

@Aspect
@Component
public class IdempotencyAspect {
  private final com.copyrightsuk.copyright.shared.security.SecretCipher cipher;
  private final ModuleDatabases databases;
  private final TransactionTemplate tx;
  private final ObjectMapper json;

  public IdempotencyAspect(
      ModuleDatabases databases,
      PlatformTransactionManager tm,
      ObjectMapper json,
      com.copyrightsuk.copyright.shared.security.SecretCipher cipher) {
    this.cipher = cipher;
    this.databases = databases;
    this.tx = new TransactionTemplate(tm);
    this.json = json;
  }

  @Around("@annotation(com.copyrightsuk.copyright.shared.utility.Command)")
  public Object execute(ProceedingJoinPoint call) {
    var request =
        ((ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()).getRequest();
    String module = call.getSignature().getDeclaringType().getPackageName().split("\\.")[3];
    var jdbc = databases.jdbc(module);
    String table = module + ".request_idempotency";
    String key = CommandKey.require(request.getHeader("Idempotency-Key"));
    String owner = Actor.current().id();
    String route = request.getMethod() + " " + request.getRequestURI();
    byte[] body =
        org.springframework.web.util.WebUtils.getNativeRequest(
                    request, ContentCachingRequestWrapper.class)
                != null
            ? org.springframework.web.util.WebUtils.getNativeRequest(
                    request, ContentCachingRequestWrapper.class)
                .getContentAsByteArray()
            : new byte[0];
    String hash =
        Hashes.sha256(
            Hashes.digest("SHA-256", body)
                + ":"
                + Objects.toString(request.getHeader("If-Match"), ""));
    final String commandKey = key;
    return tx.execute(
        status -> {
          jdbc.update(
              "insert into "
                  + table
                  + "(actor_id,operation,idempotency_key,request_hash)"
                  + " values (?,?,?,?) on conflict do nothing",
              owner,
              route,
              commandKey,
              hash);
          var row =
              jdbc.queryForMap(
                  "select request_hash,response_status,response_body,response_etag from"
                      + " "
                      + table
                      + " where actor_id=? and operation=? and"
                      + " idempotency_key=? for update",
                  owner,
                  route,
                  commandKey);
          if (!hash.equals(row.get("request_hash")))
            throw ApiException.conflict("Idempotency key was used for a different request");
          if (row.get("response_status") != null) {
            var bodyValue =
                row.get("response_body") == null
                    ? null
                    : json.readTree(cipher.decrypt((String) row.get("response_body")));
            if (((org.aspectj.lang.reflect.MethodSignature) call.getSignature()).getReturnType()
                != ResponseEntity.class) return bodyValue;
            var builder = ResponseEntity.status((Integer) row.get("response_status"));
            if (row.get("response_etag") != null) builder.eTag((String) row.get("response_etag"));
            return builder.body(bodyValue);
          }
          try {
            Object result = call.proceed();
            var response =
                result instanceof ResponseEntity<?> entity ? entity : ResponseEntity.ok(result);
            String serialized =
                response.getBody() == null
                    ? null
                    : cipher.encrypt(json.writeValueAsString(response.getBody()));
            jdbc.update(
                "update "
                    + table
                    + " set response_status=?,response_body=?,response_etag=?"
                    + " where actor_id=? and operation=? and idempotency_key=?",
                response.getStatusCode().value(),
                serialized,
                response.getHeaders().getETag(),
                owner,
                route,
                commandKey);
            return result;
          } catch (RuntimeException | Error e) {
            throw e;
          } catch (Throwable e) {
            throw new IllegalStateException(e);
          }
        });
  }
}
