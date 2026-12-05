package com.pacificaqua.domain;

import jakarta.persistence.*;

@Entity
@Table(name = "rolling_stops")
public class RollingStop {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "rolling_id", nullable = false)
  private Long rollingId;

  @Column(name = "customer_id", nullable = false)
  private Long customerId;

  @Column(name = "sort_order", nullable = false)
  private int sortOrder;

  public Long getId() { return id; }
  public Long getRollingId() { return rollingId; }
  public void setRollingId(Long rollingId) { this.rollingId = rollingId; }
  public Long getCustomerId() { return customerId; }
  public void setCustomerId(Long customerId) { this.customerId = customerId; }
  public int getSortOrder() { return sortOrder; }
  public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
