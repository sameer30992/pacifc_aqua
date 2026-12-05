package com.pacificaqua.domain;

import com.pacificaqua.domain.enums.RollingType;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "rollings")
public class Rolling {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 120)
  private String name;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private RollingType type = RollingType.STANDARD_DAILY;

  @Column(name = "repeat_daily", nullable = false)
  private boolean repeatDaily = true;

  @Column(name = "for_date")
  private LocalDate forDate;

  @Column(nullable = false)
  private boolean active = true;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt = Instant.now();

  @PreUpdate
  void onUpdate() {
    updatedAt = Instant.now();
  }

  public Long getId() { return id; }
  public String getName() { return name; }
  public void setName(String name) { this.name = name; }
  public RollingType getType() { return type; }
  public void setType(RollingType type) { this.type = type; }
  public boolean isRepeatDaily() { return repeatDaily; }
  public void setRepeatDaily(boolean repeatDaily) { this.repeatDaily = repeatDaily; }
  public LocalDate getForDate() { return forDate; }
  public void setForDate(LocalDate forDate) { this.forDate = forDate; }
  public boolean isActive() { return active; }
  public void setActive(boolean active) { this.active = active; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
