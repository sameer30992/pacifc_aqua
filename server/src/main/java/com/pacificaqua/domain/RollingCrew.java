package com.pacificaqua.domain;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "rolling_crew")
public class RollingCrew {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "rolling_id", nullable = false)
  private Long rollingId;

  /** Null = default crew for Standard Daily Rolling. */
  @Column(name = "effective_date")
  private LocalDate effectiveDate;

  @Column(name = "driver_user_id", nullable = false)
  private Long driverUserId;

  @Column(name = "helper_user_id")
  private Long helperUserId;

  public Long getId() { return id; }
  public Long getRollingId() { return rollingId; }
  public void setRollingId(Long rollingId) { this.rollingId = rollingId; }
  public LocalDate getEffectiveDate() { return effectiveDate; }
  public void setEffectiveDate(LocalDate effectiveDate) { this.effectiveDate = effectiveDate; }
  public Long getDriverUserId() { return driverUserId; }
  public void setDriverUserId(Long driverUserId) { this.driverUserId = driverUserId; }
  public Long getHelperUserId() { return helperUserId; }
  public void setHelperUserId(Long helperUserId) { this.helperUserId = helperUserId; }
}
