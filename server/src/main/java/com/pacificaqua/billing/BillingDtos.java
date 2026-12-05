package com.pacificaqua.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class BillingDtos {
  private BillingDtos() {}

  public record LedgerLine(
      Long visitId,
      String visitNo,
      Instant visitAt,
      Map<String, Integer> givenByProduct,
      BigDecimal amount,
      BigDecimal paid,
      BigDecimal balance) {}

  public record CustomerLedger(
      Long customerId,
      String customerName,
      String phone,
      String address,
      String cardNo,
      BigDecimal due,
      /** Carry-forward outstanding before the earliest selected period. */
      BigDecimal previousBalance,
      List<Integer> years,
      List<Integer> months,
      List<LedgerLine> lines,
      BigDecimal totalAmount,
      BigDecimal totalPaid,
      BigDecimal totalBalance) {}

  /**
   * @param years selected calendar years (for label / sequence)
   * @param months selected calendar months 1–12
   * @param cumulative when true, include all visits from the start through the latest selected month
   */
  public record GenerateBillRequest(
      Long customerId,
      List<Integer> years,
      List<Integer> months,
      Boolean cumulative) {}

  public record BillPreview(
      String billNo,
      CustomerLedger ledger,
      String amountInWords) {}
}
