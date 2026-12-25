package com.uit.se.doan2.edumate.planning.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.availability.domain.entity.ManualOverrideAudit;
import com.uit.se.doan2.edumate.availability.repository.ManualOverrideAuditRepository;
import com.uit.se.doan2.edumate.planning.domain.PlanRevision;
import com.uit.se.doan2.edumate.planning.domain.PlanSession;
import com.uit.se.doan2.edumate.planning.domain.PlanWarning;
import com.uit.se.doan2.edumate.planning.domain.StudySession;
import com.uit.se.doan2.edumate.planning.engine.PlanningSummary;
import com.uit.se.doan2.edumate.planning.repository.PlanRevisionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanSessionRepository;
import com.uit.se.doan2.edumate.planning.repository.PlanWarningRepository;
import com.uit.se.doan2.edumate.planning.repository.StudySessionRepository;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Action;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Base;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Mapping;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Prepared;
import com.uit.se.doan2.edumate.planning.service.ManualSessionService.Result;
import com.uit.se.doan2.edumate.planning.service.ManualSessionValidation.Candidate;
import com.uit.se.doan2.edumate.profile.domain.entity.StudentProfile;

/** Persists the already checked edit through repositories inside the caller's transaction. */
@Component
class ManualRevisionPublisher {
    private final PlanRevisionRepository revisions;
    private final PlanSessionRepository sessions;
    private final StudySessionRepository studySessions;
    private final PlanWarningRepository warnings;
    private final ManualOverrideAuditRepository audits;
    private final ManualSessionValidation validator;
    private final ObjectMapper mapper;
    private ExplanationOrigin explanationOrigin;
    @org.springframework.beans.factory.annotation.Autowired
    void setExplanationOrigin(ExplanationOrigin value) {
        this.explanationOrigin = value;
    }

    ManualRevisionPublisher(PlanRevisionRepository revisions, PlanSessionRepository sessions,
            StudySessionRepository studySessions, PlanWarningRepository warnings,
            ManualOverrideAuditRepository audits, ManualSessionValidation validator, ObjectMapper mapper) {
        this.revisions = revisions;
        this.sessions = sessions;
        this.studySessions = studySessions;
        this.warnings = warnings;
        this.audits = audits;
        this.validator = validator;
        this.mapper = mapper;
    }

    Result publish(long owner, StudentProfile profile, Base base, Action action, Prepared prepared) {
        var plan = base.plan();
        long planId = plan.getId();
        Instant now = prepared.now();
        var validation = prepared.validation();
        var snapshot = validation.snapshot();
        String source = base.draft() ? "MANUAL_DRAFT" : "MANUAL_ACTIVE";
        var summary = PlanningSummary.build(snapshot, validation.validation(), source);
        var revision = PlanRevision.draft(owner, planId, plan.reserveRevisionNumber(now),
                source, plan.getActiveRevisionId(), profile.getInputVersion(), now, now,
                mapper.writeValueAsString(summary), snapshot.rulesVersion(), snapshot.zone().getId());
        if (base.draft()) {
            revision.setManualParentRevisionId(base.revision().getId());
        }
        revision = revisions.save(revision);
        var mapping = storeRevisedRows(owner, planId, revision.getId(), action, prepared);
        if (base.draft()) {
            if (prepared.changed() != null) {
                revision.recordManualChangedLogicalSessionId(
                    mapping.get(prepared.candidates().indexOf(prepared.changed())).logicalSessionId());
            }
            base.revision().discard();
            plan.publishDraft(revision.getId(), now);
        } else {
            base.revision().supersede();
            revision.apply(now);
            plan.replaceActive(revision.getId(), now);
            profile.bumpInputVersion();
        }
        return new Result(planId, revision.getId(), profile.getInputVersion(), revision.getState(), mapping);
    }

    private List<Mapping> storeRevisedRows(long owner, long planId, long revision, Action action, Prepared prepared) {
        var mapping = new ArrayList<Mapping>();
        Long addedId = null;
        for (var row : prepared.candidates()) {
            boolean modified = row.equals(prepared.changed());
            var stored = store(owner, planId, revision, row, modified, action, prepared);
            mapping.add(new Mapping(stored.getLogicalSessionId(), stored.getId()));
            if (row.logicalId() == ManualSessionService.NEW_LOGICAL_ID) {
                addedId = stored.getLogicalSessionId();
            }
            if (modified && !prepared.conflicts().isEmpty()) {
                var detail = Map.of("conflicts", prepared.conflicts(),
                        "confirmationFingerprint", prepared.fingerprint(), "operation", action, "revisionId", revision);
                audits.save(ManualOverrideAudit.forSession(owner, stored.getId(),
                        mapper.writeValueAsString(detail), prepared.now()));
            }
        }
        for (var warning : prepared.validation().validation().warnings()) {
            String evidence = warning.evidence();
            if (addedId != null && evidence.equals(Long.toString(ManualSessionService.NEW_LOGICAL_ID))) {
                evidence = addedId.toString();
            }
            var detail = Map.of("rule", warning.rule(), "code", warning.code(), "evidence", evidence);
            warnings.save(new PlanWarning(owner, planId, revision, warning.code(), "WARNING", null, null,
                    mapper.writeValueAsString(detail), prepared.now()));
        }
        return List.copyOf(mapping);
    }

    private PlanSession store(long owner, long planId, long revision, Candidate row,
            boolean modified, Action action, Prepared prepared) {
        Instant now = prepared.now();
        long logical = row.logicalId() == ManualSessionService.NEW_LOGICAL_ID
                ? studySessions.save(new StudySession(owner, planId, now)).getId() : row.logicalId();
        var previous = row.previous();
        var original = modified ? prepared.original() : previous;
        boolean sameDecision = sameDecision(original, row);
        String decision = decision(original, row);
        String reason = sameDecision ? original.getReasonFacts()
                : ReasonFactsWriter.create(decision, "MANUAL", revision, logical, row.taskId(), row.start(),
                        row.end(), prepared.decisionDeadline(), prepared.validation().snapshot().zone(),
                        prepared.validation().snapshot().preferredPeriod());
        var copy = new PlanSession(owner, planId, revision, logical, row.taskId(), row.start(),
                row.end(), row.pinned(), sameDecision ? original.getSource() : "MANUAL", reason,
                overrideOrigin(owner, modified, sameDecision, original, row, prepared), now);
        if (sameDecision) {
            copy.inheritExplanationOrigin(explanationOrigin.copy(original));
        }
        return sessions.save(copy);
    }
    private static boolean sameDecision(PlanSession original, Candidate row) {
        return original != null && original.getTaskId() == row.taskId()
                && original.getStartAt().equals(row.start()) && original.getEndAt().equals(row.end());
    }

    private static String decision(PlanSession original, Candidate row) {
        return original == null ? "MANUAL_ADD" : original.getTaskId() != row.taskId()
                ? "MANUAL_REPLACE" : "MANUAL_RESCHEDULE";
    }

    private Long overrideOrigin(long owner, boolean modified, boolean sameDecision, PlanSession original,
            Candidate row, Prepared prepared) {
        return !modified || (sameDecision && original.isPinned() == row.pinned() && prepared.conflicts().isEmpty())
                ? validator.copyOrigin(owner, original) : null;
    }

}
