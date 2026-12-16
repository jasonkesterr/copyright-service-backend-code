package com.copyrightsuk.copyright.shared.exception;

public class ApiException extends RuntimeException {
  private final int status;
  private final String code;

  public ApiException(int status, String code, String message) {
    super(message);
    this.status = status;
    this.code = code;
  }

  public int status() {
    return status;
  }

  public String code() {
    return code;
  }

  public static ApiException missing() {
    return new ApiException(404, "NOT_FOUND", "Resource not found");
  }

  public static ApiException conflict(String message) {
    return new ApiException(409, "CONFLICT", message);
  }

  public static ApiException invalid(String message) {
    return new ApiException(422, "VALIDATION_FAILED", message);
  }

  public static ApiException forbidden() {
    return new ApiException(403, "FORBIDDEN", "Access denied");
  }

  public static ApiException unavailable() {
    return new ApiException(
        503, "DEPENDENCY_UNAVAILABLE", "A required service is unavailable; retry later");
  }
}
