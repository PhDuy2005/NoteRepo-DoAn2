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
@Table(name = "study_session")
public class StudySession {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "owner_id")
  private Long ownerId;

  @Column(name = "plan_id")
  private Long planId;

  @JdbcTypeCode(SqlTypes.TIMESTAMP)
  @Column(name = "created_at")
  private Instant createdAt;

  protected StudySession() {}

  public StudySession(long ownerId, long planId, Instant createdAt) {
    if (ownerId <= 0 || planId <= 0 || createdAt == null) {
      throw new IllegalArgumentException("Invalid session");
    }
    this.ownerId = ownerId;
    this.planId = planId;
    this.createdAt = createdAt;
  }
}
