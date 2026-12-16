package com.uit.se.doan2.edumate.planning.domain;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@lombok.Getter
@Entity
@org.hibernate.annotations.Immutable
@Table(name = "plan_warning")
public class PlanWarning {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_id")
  private Long ownerId;

  @Column(name = "plan_id")
  private Long planId;

  @Column(name = "revision_id")
  private Long revisionId;

  @Column(name = "code")
  private String code;

  @Column(name = "severity")
  private String severity;

  @Column(name = "task_id")
  private Long taskId;

  @Column(name = "minutes")
  private Integer minutes;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "evidence_json", columnDefinition = "json")
  private String evidenceJson;

  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  @Column(name = "created_at")
  private Instant createdAt;

  protected PlanWarning() {}

  public PlanWarning(
      long ownerId,
      long planId,
      long revisionId,
      String code,
      String severity,
      Long taskId,
      Integer minutes,
      String evidenceJson,
      Instant createdAt) {
    if (ownerId <= 0
        || planId <= 0
        || revisionId <= 0
        || code == null
        || code.isBlank()
        || !java.util.Set.of("INFO", "WARNING", "ERROR").contains(severity)
        || createdAt == null) {
      throw new IllegalArgumentException("Invalid warning");
    }
    this.ownerId = ownerId;
    this.planId = planId;
    this.revisionId = revisionId;
    this.code = code;
    this.severity = severity;
    this.taskId = taskId;
    this.minutes = minutes;
    this.evidenceJson = evidenceJson;
    this.createdAt = createdAt;
  }
}
