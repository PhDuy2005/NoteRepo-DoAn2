package com.uit.se.doan2.edumate.planning.service;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/** Owner-scoped check-in existence by stable logical session identity. */
public interface CheckedInSessions {
    Set<Long> findLogicalIds(long ownerId, Collection<Long> logicalIds);

    Map<Long, Summary> allocationSummaries(long ownerId, long revisionId);

    record Summary(String outcome, int actualMinutes) {}
}
