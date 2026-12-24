package com.uit.se.doan2.edumate.planning.domain;

import java.io.Serializable;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

@Entity
@Table(name = "planning_run_replan_signal")
@IdClass(ReplanSignal.Key.class)
public class ReplanSignal {
    @Id
    @Column(name = "run_id")
    private Long runId;
    @Id
    @Column(name = "signal_kind")
    private String signalKind;
    @Id
    @Column(name = "source_id")
    private Long sourceId;
    protected ReplanSignal() {}
    public ReplanSignal(long runId, String kind, long sourceId) {
        this.runId = runId;
        this.signalKind = kind;
        this.sourceId = sourceId;
    }
    public Long getRunId() {
            return runId;
        }
    public String getSignalKind() {
            return signalKind;
        }
    public Long getSourceId() {
            return sourceId;
        }
    public static class Key implements Serializable {
        public Long runId;
        public String signalKind;
        public Long sourceId;
        public Key() {}
        @Override public boolean equals(Object o) {
            if (!(o instanceof Key k)) {
                return false;
            }
            return java.util.Objects.equals(runId, k.runId) && java.util.Objects.equals(signalKind, k.signalKind)
                    && java.util.Objects.equals(sourceId, k.sourceId);
        }
        @Override public int hashCode() {
            return java.util.Objects.hash(runId, signalKind, sourceId);
        }
    }
}
