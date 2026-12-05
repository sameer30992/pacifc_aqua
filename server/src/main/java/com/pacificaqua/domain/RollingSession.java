package com.pacificaqua.domain;

import com.pacificaqua.domain.enums.RollingSessionStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "rolling_sessions")
public class RollingSession {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "rolling_id", nullable = false)
  private Long rollingId;

  @Column(name = "session_date", nullable = false)
  private LocalDate sessionDate;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.VARCHAR)
  @Column(nullable = false, length = 20)
  private RollingSessionStatus status = RollingSessionStatus.LOADED;

  @Column(name = "started_at", nullable = false)
  private Instant startedAt = Instant.now();

  @Column(name = "closed_at")
  private Instant closedAt;

  @Column(length = 500)
  private String notes;

  @Column(name = "load_lock_user_id")
  private Long loadLockUserId;

  @Column(name = "load_lock_held_at")
  private Instant loadLockHeldAt;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  private List<RollingSessionLine> lines = new ArrayList<>();

  public void addLine(RollingSessionLine line) {
    lines.add(line);
    line.setSession(this);
  }

  public Long getId() { return id; }
  public Long getRollingId() { return rollingId; }
  public void setRollingId(Long rollingId) { this.rollingId = rollingId; }
  public LocalDate getSessionDate() { return sessionDate; }
  public void setSessionDate(LocalDate sessionDate) { this.sessionDate = sessionDate; }
  public RollingSessionStatus getStatus() { return status; }
  public void setStatus(RollingSessionStatus status) { this.status = status; }
  public Instant getStartedAt() { return startedAt; }
  public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
  public Instant getClosedAt() { return closedAt; }
  public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
  public String getNotes() { return notes; }
  public void setNotes(String notes) { this.notes = notes; }
  public Long getLoadLockUserId() { return loadLockUserId; }
  public void setLoadLockUserId(Long loadLockUserId) { this.loadLockUserId = loadLockUserId; }
  public Instant getLoadLockHeldAt() { return loadLockHeldAt; }
  public void setLoadLockHeldAt(Instant loadLockHeldAt) { this.loadLockHeldAt = loadLockHeldAt; }
  public Instant getCreatedAt() { return createdAt; }
  public List<RollingSessionLine> getLines() { return lines; }
}
