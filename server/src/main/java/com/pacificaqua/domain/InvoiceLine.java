package com.pacificaqua.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "invoice_lines")
public class InvoiceLine {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "invoice_id", nullable = false)
  private Invoice invoice;

  @Column(name = "line_no", nullable = false)
  private Integer lineNo;

  @Column(nullable = false, length = 16)
  private String hsn = "2201";

  @Column(nullable = false, length = 120)
  private String description;

  @Column(nullable = false)
  private Integer qty = 0;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal rate = BigDecimal.ZERO;

  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal amount = BigDecimal.ZERO;

  public Long getId() { return id; }
  public Invoice getInvoice() { return invoice; }
  public void setInvoice(Invoice invoice) { this.invoice = invoice; }
  public Integer getLineNo() { return lineNo; }
  public void setLineNo(Integer lineNo) { this.lineNo = lineNo; }
  public String getHsn() { return hsn; }
  public void setHsn(String hsn) { this.hsn = hsn; }
  public String getDescription() { return description; }
  public void setDescription(String description) { this.description = description; }
  public Integer getQty() { return qty; }
  public void setQty(Integer qty) { this.qty = qty; }
  public BigDecimal getRate() { return rate; }
  public void setRate(BigDecimal rate) { this.rate = rate; }
  public BigDecimal getAmount() { return amount; }
  public void setAmount(BigDecimal amount) { this.amount = amount; }
}
