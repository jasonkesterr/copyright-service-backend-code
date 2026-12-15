package com.copyrightsuk.copyright.shared.exception;

import java.util.List;

public record ErrorEnvelope(Error error) {
  public record Error(String code, String message, List<Detail> details, String requestId) {}

  public record Detail(String field, String issue) {}

  public static ErrorEnvelope of(String code, String message, String requestId) {
    return new ErrorEnvelope(new Error(code, message, List.of(), requestId));
  }
}
