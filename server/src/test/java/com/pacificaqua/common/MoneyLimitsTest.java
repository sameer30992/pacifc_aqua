package com.pacificaqua.common;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class MoneyLimitsTest {

  @Test
  void requireInRangeIgnoresNull() {
    assertDoesNotThrow(() -> MoneyLimits.requireInRange(null, "Amount"));
  }

  @Test
  void requireInRangeAcceptsMax() {
    assertDoesNotThrow(() -> MoneyLimits.requireInRange(MoneyLimits.MAX, "Amount"));
    assertDoesNotThrow(() -> MoneyLimits.requireInRange(MoneyLimits.MAX.negate(), "Amount"));
  }

  @Test
  void requireInRangeRejectsOverMax() {
    BigDecimal over = MoneyLimits.MAX.add(new BigDecimal("0.01"));
    ApiException ex =
        assertThrows(ApiException.class, () -> MoneyLimits.requireInRange(over, "Rate"));
    assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
    assertEquals("Rate is too large (max " + MoneyLimits.MAX_LABEL + ")", ex.getMessage());
  }
}