package com.copyrightsuk.copyright.checkout.domain.model;

import com.copyrightsuk.copyright.shared.exception.ApiException;

public final class Pricing {
  private Pricing() {}

  public static long multiply(long unit, int quantity) {
    try {
      return Math.multiplyExact(unit, quantity);
    } catch (ArithmeticException e) {
      throw ApiException.invalid("Amount exceeds supported range");
    }
  }

  public static long tax(long line, int basisPoints) {
    return java.math.BigDecimal.valueOf(line)
        .multiply(java.math.BigDecimal.valueOf(basisPoints))
        .divide(java.math.BigDecimal.valueOf(10000), 0, java.math.RoundingMode.HALF_UP)
        .longValueExact();
  }

  public static long add(long a, long b) {
    try {
      return Math.addExact(a, b);
    } catch (ArithmeticException e) {
      throw ApiException.invalid("Amount exceeds supported range");
    }
  }
}
