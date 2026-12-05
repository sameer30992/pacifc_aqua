package com.pacificaqua.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "visit_audits")
public class VisitAudit {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "visit_id", nullable = false)
  private Long visitId;

  @Column(nullable = false, length = 20)
  private String action;

  @Column(name = "actor_id")
  private Long actorId;

  @Column(name = "actor_name", length = 120)
  private String actorName;

  @Column(length = 500)
  private String summary;

  @Column(name = "before_json", columnDefinition = "LONGTEXT")
  private String beforeJson;

  @Column(name = "after_json", columnDefinition = "LONGTEXT")
  private String afterJson;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt = Instant.now();

  public Long getId() { return id; }
  public Long getVisitId() { return visitId; }
  public void setVisitId(Long visitId) { this.visitId = visitId; }
  public String getAction() { return action; }
  public void setAction(String action) { this.action = action; }
  public Long getActorId() { return actorId; }
  public void setActorId(Long actorId) { this.actorId = actorId; }
  public String getActorName() { return actorName; }
  public void setActorName(String actorName) { this.actorName = actorName; }
  public String getSummary() { return summary; }
  public void setSummary(String summary) { this.summary = summary; }
  public String getBeforeJson() { return beforeJson; }
  public void setBeforeJson(String beforeJson) { this.beforeJson = beforeJson; }
  public String getAfterJson() { return afterJson; }
  public void setAfterJson(String afterJson) { this.afterJson = afterJson; }
  public Instant getCreatedAt() { return createdAt; }
}
