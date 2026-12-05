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
      BigDecimal balance,
      /** True when this P&S entry was already included on a tax invoice. */
      boolean billed,
      Long billedInvoiceId,
      String billedInvoiceNo) {}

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
      BigDecimal totalBalance,
      /** Count of unbilled P&S rows in the selected months. */
      int unbilledCount) {}

  /**
   * @param years selected calendar years
   * @param months selected calendar months 1–12
   * @param persist when true, assign invoice no., save invoice, mark visits billed
   */
  public record GenerateBillRequest(
      Long customerId,
      List<Integer> years,
      List<Integer> months,
      Boolean persist) {}

  public record BillLine(
      int nos,
      String hsn,
      String description,
      int qty,
      BigDecimal rate,
      BigDecimal amount) {}

  public record BillPreview(
      String billNo,
      boolean persisted,
      String periodLabel,
      CustomerLedger ledger,
      List<BillLine> productLines,
      String amountInWords) {}

  public record InvoiceSummary(
      Long id,
      String invoiceNo,
      Instant invoiceAt,
      String periodLabel,
      BigDecimal amountTotal,
      BigDecimal amountPaid,
      BigDecimal balanceDue) {}
}
