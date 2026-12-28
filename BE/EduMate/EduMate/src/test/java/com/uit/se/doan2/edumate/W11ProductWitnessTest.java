package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;

class W11ProductWitnessTest {
    private static final String SUCCESS = "success";

    @Test
    void startAndFinalDraftVerificationDoNotEstablishFirstPassValidity() {
        var events = List.of(validation("started", ""), W11Harness.JSON.readTree("""
                {"type":"verifier","role":"verifier","status":"success"}
                """));
        assertThat(W11ProductWitness.firstCandidate(events, PlanningStrategyType.MULTI_AGENT))
                .isEqualTo("UNAVAILABLE");
    }

    @Test
    void laterVerifiedCandidateDoesNotReplaceAnUnobservedFirstVerdict() {
        var events = List.of(validation("started", ""), validation(SUCCESS, ""));
        assertThat(W11ProductWitness.firstCandidate(events, PlanningStrategyType.MULTI_AGENT))
                .isEqualTo("UNAVAILABLE");
    }

    @Test
    void firstRejectedCandidateStaysInvalidWhenLaterCandidatePasses() {
        var events = List.of(validation("failed", "VALIDATION_FAILED"), validation(SUCCESS, ""));
        assertThat(W11ProductWitness.firstCandidate(events, PlanningStrategyType.MULTI_AGENT)).isEqualTo("INVALID");
    }

    @Test
    void explicitSuccessfulPlannerValidationCountsAsValid() {
        var events = List.of(validation(SUCCESS, ""));
        assertThat(W11ProductWitness.firstCandidate(events, PlanningStrategyType.MULTI_AGENT)).isEqualTo("VALID");
    }

    @Test
    void malformedToolArgumentsDoNotCountAsACandidate() {
        var events = List.of(validation("failed", "INVALID_ARGUMENTS"), validation(SUCCESS, ""));
        assertThat(W11ProductWitness.firstCandidate(events, PlanningStrategyType.SINGLE_AGENT)).isEqualTo("VALID");
    }

    @Test
    void operationalFailureDoesNotEstablishThatTheCandidateWasInvalid() {
        var events = List.of(validation("failed", "COMPUTE_DEADLINE"));
        assertThat(W11ProductWitness.firstCandidate(events, PlanningStrategyType.MULTI_AGENT))
                .isEqualTo("UNAVAILABLE");
    }

    private static JsonNode validation(String status, String error) {
        return W11Harness.JSON.createObjectNode().put("type", "tool_call").put("tool", "validate_plan")
                .put("role", "planner").put("status", status).put("error", error);
    }
}
