package com.uit.se.doan2.edumate.progress.service;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.planning.service.CheckedInSessions;
import com.uit.se.doan2.edumate.progress.repository.SessionCheckInRepository;
import com.uit.se.doan2.edumate.progress.repository.SessionCheckInRepository.AllocationSummary;

@Component
public final class CheckInLedgerReader implements CheckedInSessions {
    private final SessionCheckInRepository ledger;

    public CheckInLedgerReader(SessionCheckInRepository ledger) {
        this.ledger = ledger;
    }

    @Override
    public Set<Long> findLogicalIds(long ownerId, Collection<Long> logicalIds) {
        return logicalIds.isEmpty() ? Set.of() : ledger.findLogicalIds(ownerId, logicalIds);
    }

    @Override
    public Map<Long, Summary> allocationSummaries(long ownerId, long revisionId) {
        return ledger.allocationSummaries(ownerId, revisionId).stream()
                .collect(Collectors.toMap(AllocationSummary::getAllocationId,
                        row -> new Summary(row.getOutcome().name(), row.getActualMinutes())));
    }
}
