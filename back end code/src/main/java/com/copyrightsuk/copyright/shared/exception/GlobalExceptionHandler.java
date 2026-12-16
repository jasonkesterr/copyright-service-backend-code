package com.copyrightsuk.copyright.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class GlobalExceptionHandler {
  private ResponseEntity<ErrorEnvelope> error(
      int status, String code, String message, HttpServletRequest r) {
    return ResponseEntity.status(status)
        .body(ErrorEnvelope.of(code, message, (String) r.getAttribute("requestId")));
  }

  @ExceptionHandler(ApiException.class)
  ResponseEntity<ErrorEnvelope> api(ApiException e, HttpServletRequest r) {
    return error(e.status(), e.code(), e.getMessage(), r);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  ResponseEntity<ErrorEnvelope> validation(
      MethodArgumentNotValidException e, HttpServletRequest r) {
    var details =
        e.getBindingResult().getFieldErrors().stream()
            .map(f -> new ErrorEnvelope.Detail(f.getField(), f.getDefaultMessage()))
            .distinct()
            .toList();
    return ResponseEntity.badRequest()
        .body(
            new ErrorEnvelope(
                new ErrorEnvelope.Error(
                    "INVALID_REQUEST",
                    "Request validation failed",
                    details,
                    (String) r.getAttribute("requestId"))));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    ConstraintViolationException.class,
    MethodArgumentTypeMismatchException.class,
    org.springframework.web.bind.MissingServletRequestParameterException.class,
    org.springframework.web.method.annotation.HandlerMethodValidationException.class
  })
  ResponseEntity<ErrorEnvelope> bad(Exception e, HttpServletRequest r) {
    return error(400, "INVALID_REQUEST", "Invalid request fields or format", r);
  }

  @ExceptionHandler({
    ObjectOptimisticLockingFailureException.class,
    DataIntegrityViolationException.class
  })
  ResponseEntity<ErrorEnvelope> conflict(Exception e, HttpServletRequest r) {
    return error(
        409, "CONFLICT", "The resource changed or conflicts with an existing operation", r);
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<ErrorEnvelope> denied(Exception e, HttpServletRequest r) {
    return error(403, "FORBIDDEN", "Access denied", r);
  }

  @ExceptionHandler(NoResourceFoundException.class)
  ResponseEntity<ErrorEnvelope> missing(Exception e, HttpServletRequest r) {
    return error(404, "NOT_FOUND", "Resource not found", r);
  }

  @ExceptionHandler(org.springframework.security.oauth2.jwt.JwtException.class)
  ResponseEntity<ErrorEnvelope> invalidToken(Exception e, HttpServletRequest r) {
    return error(401, "INVALID_TOKEN", "Sign in again", r);
  }

  @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
  ResponseEntity<ErrorEnvelope> media(Exception e, HttpServletRequest r) {
    return error(415, "UNSUPPORTED_MEDIA_TYPE", "A supported content type is required", r);
  }

  @ExceptionHandler(org.springframework.web.HttpRequestMethodNotSupportedException.class)
  ResponseEntity<ErrorEnvelope> method(Exception e, HttpServletRequest r) {
    return error(405, "METHOD_NOT_ALLOWED", "Unsupported method", r);
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<ErrorEnvelope> unexpected(Exception e, HttpServletRequest r) {
    org.slf4j.LoggerFactory.getLogger(getClass())
        .error("Request {} failed: {}", r.getAttribute("requestId"), e.getClass().getSimpleName());
    return error(500, "INTERNAL_ERROR", "Request could not be completed", r);
  }
}
