package com.uit.se.doan2.edumate.planning.domain;

import java.io.Serializable;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "weekly_replan_signal_ack")
@IdClass(ReplanSignalAck.Key.class)
public class ReplanSignalAck {
    @Id
    @Column(name = "owner_id")
    private Long ownerId;
    @Id
    @Column(name = "week_start")
    private LocalDate weekStart;
    @Id
    @Column(name = "signal_kind")
    private String signalKind;
    @Id
    @Column(name = "source_id")
    private Long sourceId;
    @Column(name = "plan_id", nullable = false)
    private Long planId;
    @Column(name = "applied_revision_id", nullable = false)
    private Long appliedRevisionId;
    protected ReplanSignalAck() {}
    public ReplanSignalAck(long owner, LocalDate week, String kind, long source, long plan, long revision) {
        ownerId = owner;
        weekStart = week;
        signalKind = kind;
        sourceId = source;
        planId = plan;
        appliedRevisionId = revision;
    }
    public String getSignalKind() {
            return signalKind;
        }
    public Long getSourceId() {
            return sourceId;
        }
    public static class Key implements Serializable {
        public Long ownerId;
        public LocalDate weekStart;
        public String signalKind;
        public Long sourceId;
        public Key() {}
        @Override public boolean equals(Object o) {
            if (!(o instanceof Key k)) {
                return false;
            }
            return java.util.Objects.equals(ownerId, k.ownerId) && java.util.Objects.equals(weekStart, k.weekStart)
                    && java.util.Objects.equals(signalKind, k.signalKind)
                    && java.util.Objects.equals(sourceId, k.sourceId);
        }
        @Override public int hashCode() {
            return java.util.Objects.hash(ownerId, weekStart, signalKind, sourceId);
        }
    }
}
