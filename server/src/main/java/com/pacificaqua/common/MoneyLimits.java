package com.pacificaqua.common;

import java.math.BigDecimal;

/** Matches DECIMAL(12,2) money columns in the schema. */
public final class MoneyLimits {
  public static final BigDecimal MAX = new BigDecimal("9999999999.99");
  public static final String MAX_LABEL = "₹9,99,99,99,999.99";

  private MoneyLimits() {}

  public static void requireInRange(BigDecimal amount, String label) {
    if (amount == null) return;
    if (amount.abs().compareTo(MAX) > 0) {
      throw ApiException.badRequest(label + " is too large (max " + MAX_LABEL + ")");
    }
  }
}
