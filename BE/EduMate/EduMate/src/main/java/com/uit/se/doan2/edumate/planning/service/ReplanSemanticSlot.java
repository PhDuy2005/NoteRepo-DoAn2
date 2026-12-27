package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;

/** Physical copies of the same confirmation represent the same scheduled work. */
record ReplanSemanticSlot(long taskId, Instant start, Instant end, boolean pinned, Long auditOrigin) {
    static ReplanSemanticSlot of(PlanSession row, Long auditOrigin) {
        return new ReplanSemanticSlot(row.getTaskId(), row.getStartAt(), row.getEndAt(), row.isPinned(), auditOrigin);
    }

    static Map<ReplanSemanticSlot, Long> counts(Stream<ReplanSemanticSlot> slots) {
        return slots.collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
    }
}
