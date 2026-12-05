package com.pacificaqua.domain;

import com.pacificaqua.domain.enums.StockPurchaseSource;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "stock_purchases")
public class StockPurchase {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "product_id", nullable = false)
  private Long productId;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private StockPurchaseSource source = StockPurchaseSource.PURCHASE;

  @Column(nullable = false)
  private Integer qty;

  @Column(name = "qty_remaining", nullable = false)
  private Integer qtyRemaining;

  @Column(name = "unit_cost", nullable = false, precision = 12, scale = 2)
  private BigDecimal unitCost = BigDecimal.ZERO;

  @Column(name = "amount_paid", nullable = false, precision = 12, scale = 2)
  private BigDecimal amountPaid = BigDecimal.ZERO;

  @Column(name = "purchased_at", nullable = false)
  private Instant purchasedAt = Instant.now();

  @Column(length = 255)
  private String note;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  public Long getId() { return id; }
  public Long getProductId() { return productId; }
  public void setProductId(Long productId) { this.productId = productId; }
  public StockPurchaseSource getSource() { return source; }
  public void setSource(StockPurchaseSource source) { this.source = source; }
  public Integer getQty() { return qty; }
  public void setQty(Integer qty) { this.qty = qty; }
  public Integer getQtyRemaining() { return qtyRemaining; }
  public void setQtyRemaining(Integer qtyRemaining) { this.qtyRemaining = qtyRemaining; }
  public BigDecimal getUnitCost() { return unitCost; }
  public void setUnitCost(BigDecimal unitCost) { this.unitCost = unitCost; }
  public BigDecimal getAmountPaid() { return amountPaid; }
  public void setAmountPaid(BigDecimal amountPaid) { this.amountPaid = amountPaid; }
  public Instant getPurchasedAt() { return purchasedAt; }
  public void setPurchasedAt(Instant purchasedAt) { this.purchasedAt = purchasedAt; }
  public String getNote() { return note; }
  public void setNote(String note) { this.note = note; }
  public Instant getCreatedAt() { return createdAt; }
}
