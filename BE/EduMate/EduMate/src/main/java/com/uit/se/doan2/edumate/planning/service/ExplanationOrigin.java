package com.uit.se.doan2.edumate.planning.service;

import java.util.Objects;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;

/** Carries legacy evidence only along the actual parent chain. */
@Component
class ExplanationOrigin {
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final ObjectMapper mapper;
    ExplanationOrigin(PlanRevisionRepository revisions, PlanSessionRepository sessions, ObjectMapper mapper) {
        this.revisions = revisions;
        this.sessions = sessions;
        this.mapper = mapper;
    }
    Long copy(PlanSession parent) {
        Long explicit = parent.getExplanationOriginRevisionId();
        if (!hasFacts(parent, explicit)) {
            return null;
        }
        if (!hasLegacyFacts(parent, explicit)) {
            return null;
        }
        long revisionId = explicit == null ? parent.getRevisionId() : explicit;
        boolean valid = validOrigin(parent, revisionId);
        if (!valid && explicit != null) {
            throw new IllegalStateException("Invalid explanation origin");
        }
        return valid ? revisionId : null;
    }
    private static boolean hasFacts(PlanSession parent, Long explicit) {
        if (parent.getReasonFacts() == null) {
            if (explicit != null) {
                throw new IllegalStateException("Explanation origin without facts");
            }
            return false;
        }
        return true;
    }
    private boolean hasLegacyFacts(PlanSession parent, Long explicit) {
        try {
            if (mapper.readTree(parent.getReasonFacts()).has("schemaVersion")) {
                if (explicit != null) {
                    throw new IllegalStateException("Unexpected explanation origin");
                }
                return false;
            }
        } catch (tools.jackson.core.JacksonException badJson) {
            if (explicit != null) {
                throw new IllegalStateException("Invalid explanation origin", badJson);
            }
            return false;
        }
        return true;
    }
    private boolean validOrigin(PlanSession parent, long revisionId) {
        var revision = revisions.findByOwnerIdAndPlanIdAndId(parent.getOwnerId(), parent.getPlanId(), revisionId)
                .orElse(null);
        boolean validRevision = revision != null && "GENERATE".equals(revision.getSource())
                && revision.getBaseActiveRevisionId() == null;
        var origin = validRevision ? sessions.findByOwnerIdAndPlanIdAndRevisionIdAndLogicalSessionId(
                parent.getOwnerId(), parent.getPlanId(), revisionId, parent.getLogicalSessionId()).orElse(null) : null;
        boolean valid = origin != null && origin.getExplanationOriginRevisionId() == null
                && origin.sameExecution(parent) && Objects.equals(origin.getSource(), parent.getSource())
                && Objects.equals(origin.getReasonFacts(), parent.getReasonFacts());
        return valid;
    }

}
