package com.pacificaqua.domain.enums;

public enum StockPurchaseSource {
  /** Admin added stock (counts toward Bought / Paid on P&S). */
  PURCHASE,
  /** Seeded from existing stock at migration / first use. */
  OPENING,
  /** Returned to inventory when a sale is voided or qty reduced. */
  RESTOCK
}
