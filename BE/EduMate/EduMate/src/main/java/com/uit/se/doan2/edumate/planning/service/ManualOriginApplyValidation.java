package com.uit.se.doan2.edumate.planning.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;

import com.uit.se.doan2.edumate.common.error.AppException;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;

final class ManualOriginApplyValidation {
    private static final String STALE_PLAN = "STALE_PLAN";
    private final PlanSessionRepository sessions;
    private final PlanRevisionRepository revisions;
    private final ManualSessionValidation manualValidation;
    private final ExplanationOrigin explanationOrigin;

    ManualOriginApplyValidation(PlanSessionRepository sessions, PlanRevisionRepository revisions,
            ManualSessionValidation manualValidation, ExplanationOrigin explanationOrigin) {
        this.sessions = sessions;
        this.revisions = revisions;
        this.manualValidation = manualValidation;
        this.explanationOrigin = explanationOrigin;
    }

    void validateManualOrigins(long owner, long planId,
            com.uit.se.doan2.edumate.planning.domain.PlanRevision revision, List<PlanSession> rows) {
        var parentId = revision.getManualParentRevisionId();
        var parent = parentId == null ? java.util.Map.<Long, PlanSession>of() : sessions
                .findByOwnerIdAndPlanIdAndRevisionIdOrderByStartAtAscIdAsc(owner, planId, parentId)
                .stream().collect(Collectors.toMap(PlanSession::getLogicalSessionId, s -> s));
        if (parentId != null) {
            revisions.findByOwnerIdAndPlanIdAndId(owner, planId, parentId)
                .orElseThrow(() -> conflict(STALE_PLAN));
        }
        for (var row : rows) {
            Long effective = manualValidation.copyOrigin(owner, row);
            if (row.getExplanationOriginRevisionId() != null) {
                explanationOrigin.copy(row);
            }
            if (parentId == null) {
                continue;
            }
            validateManualParent(owner, revision, row, effective, parent);
        }
    }

    private void validateManualParent(long owner, com.uit.se.doan2.edumate.planning.domain.PlanRevision revision,
            PlanSession row, Long effective, java.util.Map<Long, PlanSession> parent) {
            if (java.util.Objects.equals(effective, row.getId())
                    && !java.util.Objects.equals(revision.getManualChangedLogicalSessionId(),
                            row.getLogicalSessionId())) {
                throw conflict(STALE_PLAN);
            }
            var old = parent.get(row.getLogicalSessionId());
            if (old != null && old.sameExecution(row)) {
                validateSameExecution(owner, old, row, effective);
            } else if (row.getOverrideOriginAllocationId() != null || row.getExplanationOriginRevisionId() != null) {
                throw conflict(STALE_PLAN);
            }
    }

    private void validateSameExecution(long owner, PlanSession old, PlanSession row, Long effective) {
        validateExplanation(old, row);
                if (old.isPinned() == row.isPinned() && !java.util.Objects.equals(effective, row.getId())
                        && !java.util.Objects.equals(manualValidation.copyOrigin(owner, old),
                                row.getOverrideOriginAllocationId())) {
                    throw conflict(STALE_PLAN);
                }
                if (old.isPinned() != row.isPinned() && row.getOverrideOriginAllocationId() != null) {
                    throw conflict(STALE_PLAN);
                }
    }

    private void validateExplanation(PlanSession old, PlanSession row) {
                if (!java.util.Objects.equals(old.getSource(), row.getSource())
                        || !java.util.Objects.equals(old.getReasonFacts(), row.getReasonFacts())
                        || !java.util.Objects.equals(explanationOrigin.copy(old),
                                row.getExplanationOriginRevisionId())) {
                    throw conflict(STALE_PLAN);
                }
    }

    private static AppException conflict(String code) {
        return new AppException(HttpStatus.CONFLICT, code, Map.of("code", code));
    }
}
