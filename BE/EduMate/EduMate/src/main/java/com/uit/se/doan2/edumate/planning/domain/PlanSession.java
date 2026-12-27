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
@Table(name = "plan_session")
public class PlanSession {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_id")
  private Long ownerId;

  @Column(name = "plan_id")
  private Long planId;

  @Column(name = "revision_id")
  private Long revisionId;

  @Column(name = "logical_session_id")
  private Long logicalSessionId;

  @Column(name = "task_id")
  private Long taskId;

  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  @Column(name = "start_at")
  private Instant startAt;

  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  @Column(name = "end_at")
  private Instant endAt;

  @Column(name = "pinned")
  private boolean pinned;

  @Column(name = "source")
  private String source;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "reason_facts", columnDefinition = "json")
  private String reasonFacts;

  @Column(name = "override_origin_allocation_id")
  private Long overrideOriginAllocationId;

  @Column(name = "explanation_origin_revision_id")
  private Long explanationOriginRevisionId;

  public void inheritExplanationOrigin(Long revisionId) {
    if (revisionId != null && revisionId <= 0) {
        throw new IllegalArgumentException("Invalid explanation origin");
    }
    this.explanationOriginRevisionId = revisionId;
  }

  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  @Column(name = "created_at")
  private Instant createdAt;

  protected PlanSession() {}

  public PlanSession(
      long ownerId,
      long planId,
      long revisionId,
      long logicalSessionId,
      long taskId,
      Instant startAt,
      Instant endAt,
      boolean pinned,
      String source,
      String reasonFacts,
      Long overrideOriginAllocationId,
      Instant createdAt) {
    validateIdentity(ownerId, planId, revisionId, logicalSessionId, taskId);
    validateContent(startAt, endAt, source, createdAt);
    this.ownerId = ownerId;
    this.planId = planId;
    this.revisionId = revisionId;
    this.logicalSessionId = logicalSessionId;
    this.taskId = taskId;
    this.startAt = startAt;
    this.endAt = endAt;
    this.pinned = pinned;
    this.source = source;
    this.reasonFacts = reasonFacts;
    this.overrideOriginAllocationId = overrideOriginAllocationId;
    this.createdAt = createdAt;
  }
  private static void validateIdentity(long ownerId, long planId, long revisionId,
      long logicalSessionId, long taskId) {
    if (ownerId <= 0 || planId <= 0 || revisionId <= 0 || logicalSessionId <= 0 || taskId <= 0) {
      throw new IllegalArgumentException("Invalid allocation identity");
    }
  }

  public boolean sameExecution(PlanSession other) {
    return other != null && logicalSessionId.equals(other.logicalSessionId) && taskId.equals(other.taskId)
        && startAt.equals(other.startAt) && endAt.equals(other.endAt);
  }

  private static void validateContent(Instant startAt, Instant endAt, String source, Instant createdAt) {
    if (startAt == null || endAt == null || !startAt.isBefore(endAt) || createdAt == null
        || !java.util.Set.of("AI", "RULE_BASED", "MANUAL").contains(source)) {
      throw new IllegalArgumentException("Invalid allocation content");
    }
  }

}
