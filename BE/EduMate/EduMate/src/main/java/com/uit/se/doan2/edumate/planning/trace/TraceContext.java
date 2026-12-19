package com.uit.se.doan2.edumate.planning.trace;

/** Independent lifecycle and sequence for one execution, never a business identifier. */
public final class TraceContext {
    final String id = java.util.UUID.randomUUID().toString();
    final TraceVersions versions;
    final String caseId;
    long sequence;
    boolean failed;
    TraceContext(TraceVersions versions, String caseId) {
        this.versions = versions;
        this.caseId = caseId;
    }
    public String id() {
        return id;
    }
    public synchronized boolean hasFailure() {
        return failed;
    }
}
