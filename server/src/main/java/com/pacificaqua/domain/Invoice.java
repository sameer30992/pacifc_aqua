package com.pacificaqua.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "invoices")
public class Invoice {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "invoice_no", nullable = false, unique = true, length = 32)
  private String invoiceNo;

  @Column(name = "customer_id", nullable = false)
  private Long customerId;

  @Column(name = "invoice_at", nullable = false)
  private Instant invoiceAt = Instant.now();

  @Column(name = "period_label", nullable = false, length = 120)
  private String periodLabel;

  @Column(name = "years_json", nullable = false, length = 120)
  private String yearsJson;

  @Column(name = "months_json", nullable = false, length = 80)
  private String monthsJson;

  @Column(name = "previous_balance", nullable = false, precision = 12, scale = 2)
  private BigDecimal previousBalance = BigDecimal.ZERO;

  @Column(name = "amount_total", nullable = false, precision = 12, scale = 2)
  private BigDecimal amountTotal = BigDecimal.ZERO;

  @Column(name = "amount_paid", nullable = false, precision = 12, scale = 2)
  private BigDecimal amountPaid = BigDecimal.ZERO;

  @Column(name = "balance_due", nullable = false, precision = 12, scale = 2)
  private BigDecimal balanceDue = BigDecimal.ZERO;

  @Column(name = "amount_in_words", nullable = false, length = 255)
  private String amountInWords;

  @Column(name = "created_by")
  private Long createdBy;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  @OrderBy("lineNo ASC")
  private List<InvoiceLine> lines = new ArrayList<>();

  public void addLine(InvoiceLine line) {
    lines.add(line);
    line.setInvoice(this);
  }

  public Long getId() { return id; }
  public String getInvoiceNo() { return invoiceNo; }
  public void setInvoiceNo(String invoiceNo) { this.invoiceNo = invoiceNo; }
  public Long getCustomerId() { return customerId; }
  public void setCustomerId(Long customerId) { this.customerId = customerId; }
  public Instant getInvoiceAt() { return invoiceAt; }
  public void setInvoiceAt(Instant invoiceAt) { this.invoiceAt = invoiceAt; }
  public String getPeriodLabel() { return periodLabel; }
  public void setPeriodLabel(String periodLabel) { this.periodLabel = periodLabel; }
  public String getYearsJson() { return yearsJson; }
  public void setYearsJson(String yearsJson) { this.yearsJson = yearsJson; }
  public String getMonthsJson() { return monthsJson; }
  public void setMonthsJson(String monthsJson) { this.monthsJson = monthsJson; }
  public BigDecimal getPreviousBalance() { return previousBalance; }
  public void setPreviousBalance(BigDecimal previousBalance) { this.previousBalance = previousBalance; }
  public BigDecimal getAmountTotal() { return amountTotal; }
  public void setAmountTotal(BigDecimal amountTotal) { this.amountTotal = amountTotal; }
  public BigDecimal getAmountPaid() { return amountPaid; }
  public void setAmountPaid(BigDecimal amountPaid) { this.amountPaid = amountPaid; }
  public BigDecimal getBalanceDue() { return balanceDue; }
  public void setBalanceDue(BigDecimal balanceDue) { this.balanceDue = balanceDue; }
  public String getAmountInWords() { return amountInWords; }
  public void setAmountInWords(String amountInWords) { this.amountInWords = amountInWords; }
  public Long getCreatedBy() { return createdBy; }
  public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
  public Instant getCreatedAt() { return createdAt; }
  public List<InvoiceLine> getLines() { return lines; }
}
