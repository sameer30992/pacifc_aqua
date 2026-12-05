package com.pacificaqua.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "rolling_session_lines")
public class RollingSessionLine {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "session_id", nullable = false)
  private RollingSession session;

  @Column(name = "product_id", nullable = false)
  private Long productId;

  @Column(name = "qty_lifted", nullable = false)
  private int qtyLifted;

  @Column(name = "qty_delivered", nullable = false)
  private int qtyDelivered;

  @Column(name = "qty_returned_full", nullable = false)
  private int qtyReturnedFull;

  @Column(name = "qty_empties", nullable = false)
  private int qtyEmpties;

  @Column(name = "variance_note", length = 500)
  private String varianceNote;

  public Long getId() { return id; }
  public RollingSession getSession() { return session; }
  public void setSession(RollingSession session) { this.session = session; }
  public Long getProductId() { return productId; }
  public void setProductId(Long productId) { this.productId = productId; }
  public int getQtyLifted() { return qtyLifted; }
  public void setQtyLifted(int qtyLifted) { this.qtyLifted = qtyLifted; }
  public int getQtyDelivered() { return qtyDelivered; }
  public void setQtyDelivered(int qtyDelivered) { this.qtyDelivered = qtyDelivered; }
  public int getQtyReturnedFull() { return qtyReturnedFull; }
  public void setQtyReturnedFull(int qtyReturnedFull) { this.qtyReturnedFull = qtyReturnedFull; }
  public int getQtyEmpties() { return qtyEmpties; }
  public void setQtyEmpties(int qtyEmpties) { this.qtyEmpties = qtyEmpties; }
  public String getVarianceNote() { return varianceNote; }
  public void setVarianceNote(String varianceNote) { this.varianceNote = varianceNote; }
}
