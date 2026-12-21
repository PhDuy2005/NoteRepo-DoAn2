package com.uit.se.doan2.edumate.planning.trace;

/** Independent lifecycle and sequence for one execution, never a business identifier. */
public final class TraceContext {
    final String id = java.util.UUID.randomUUID().toString();
    final TraceVersions versions;
    final String caseId;
    final String correlationId;
    long sequence;
    boolean failed;
    TraceContext(TraceVersions versions, String caseId, String correlationId) {
        this.versions = versions;
        this.caseId = caseId;
        this.correlationId = correlationId;
    }
    public String id() {
        return id;
    }
    public synchronized boolean hasFailure() {
        return failed;
    }
}
