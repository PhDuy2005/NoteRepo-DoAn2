package com.uit.se.doan2.edumate.planning.provider;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import com.uit.se.doan2.edumate.planning.engine.PlanningAgentFacts;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

/** Run-local capabilities; all references remain scoped to this instance. */
final class MultiAgentTools {
    enum Role { PLANNER, CRITIC }
    private enum Observation { FRAGMENTATION, PREFERENCE, BALANCE, NONE }
    private record CritiqueFeedback(String candidateRef, Observation observation) { }
    private static final String CANDIDATE_REF = "candidateRef";
    private static final ToolDefinition CRITIQUE = ToolDefinition.builder().name("report_critique")
            .description("Report a structured observation about a verified candidate.")
            .inputSchema("{\"type\":\"object\",\"properties\":{\"candidateRef\":{\"type\":\"string\",\"maxLength\":38,"
                    + "\"description\":\"Copy the opaque verified candidate reference supplied for this "
                    + "critique in the current run.\"},"
                    + "\"observation\":{\"type\":\"string\",\"enum\":[\"FRAGMENTATION\",\"PREFERENCE\",\"BALANCE\","
                    + "\"NONE\"]}},\"required\":[\"candidateRef\",\"observation\"],\"additionalProperties\":false}")
            .build();
    private final SingleAgentTools planner;
    private final PlanningSnapshot snapshot;
    private final PlanningExecutionContext context;
    private final Map<String, CritiqueFeedback> critiques = new HashMap<>();

    MultiAgentTools(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        this.snapshot = snapshot;
        this.context = context;
        planner = new SingleAgentTools(snapshot, context);
    }

    String userContext() {
        return planner.userContext();
    }

    PlanningEngine.Result lookup(String ref) {
        return planner.candidate(ref);
    }

    boolean hasVerifiedCandidate() {
        return planner.hasVerifiedCandidate();
    }

    Map<String, Object> repairContext(String ref) {
        return planner.repairContext(ref);
    }

    synchronized Map<String, Object> critiqueContext(String critiqueRef, String candidateRef) {
        var feedback = critiques.get(critiqueRef);
        return feedback != null && feedback.candidateRef().equals(candidateRef)
                ? Map.of(CANDIDATE_REF, feedback.candidateRef(), "observation", feedback.observation().name()) : null;
    }

    static String contract() {
        return SingleAgentTools.contract() + CRITIQUE.name() + CRITIQUE.inputSchema();
    }

    List<ToolCallback> callbacks(Role role) {
        if (role == Role.PLANNER) {
            return planner.plannerCallbacks();
        }
        return List.of(new ToolCallback() {
            public ToolDefinition getToolDefinition() {
                return CRITIQUE;
            }
            public String call(String arguments) {
                throw new UnsupportedOperationException();
            }
        });
    }

    String dispatch(Role role, String name, String arguments, int ordinal, String boundRef) {
        if (role == Role.PLANNER) {
            var tool = SingleAgentTools.Tool.recognized(name);
            if (tool == null || tool == SingleAgentTools.Tool.SUBMIT) {
                return error("TOOL_NOT_ALLOWED");
            }
            String response = planner.dispatchPlanner(tool, arguments, ordinal);
            if (tool == SingleAgentTools.Tool.VALIDATE) {
                var result = SingleAgentTools.JSON.readTree(response);
                if (result.has(CANDIDATE_REF)) {
                    return summarize(result.get(CANDIDATE_REF).asString());
                }
            }
            return response;
        }
        if (!CRITIQUE.name().equals(name)) {
            return error("TOOL_NOT_ALLOWED");
        }
        return critique(arguments, boundRef);
    }

    private String summarize(String ref) {
        var candidate = lookup(ref);
        var totals = PlanningAgentFacts.baselineMinutes(snapshot, candidate);
        var demands = PlanningAgentFacts.demands(snapshot);
        int allocated = demands.stream().mapToInt(d -> totals.getOrDefault(d.task().id(), 0)).sum();
        int shortfall = demands.stream().mapToInt(d -> Math.max(0,
                d.task().remainingMinutes() - d.task().reservedOtherWeeksMinutes()
                        - totals.getOrDefault(d.task().id(), 0))).sum();
        var priority = demands.stream().limit(32).map(d -> totals.getOrDefault(d.task().id(), 0)).toList();
        String summarized = SingleAgentTools.JSON.writeValueAsString(Map.of(
                "code", "VALIDATED", CANDIDATE_REF, ref,
                "summary", Map.of("allocatedMinutes", allocated, "shortfallMinutes", shortfall,
                        "priorityMinutes", priority, "priorityTruncated", demands.size() > priority.size(),
                        "allocationCount", candidate.allocations().size(),
                        "warningCodes", candidate.warnings().stream().map(PlanningEngine.Finding::code)
                                .distinct().sorted().toList())));
        return SingleAgentTools.bytes(summarized) <= context.agentPolicy().maxToolBytes()
                ? summarized : error("RESULT_LIMIT");
    }

    private synchronized String critique(String arguments, String boundRef) {
        try {
            var node = SingleAgentTools.JSON.readTree(arguments);
            PlanningProviderRows.exact(node, Set.of(CANDIDATE_REF, "observation"));
            var ref = node.get(CANDIDATE_REF);
            var observation = node.get("observation");
            if (!ref.isTextual() || ref.asString().length() > 38 || !observation.isTextual()) {
                return error("INVALID_ARGUMENTS");
            }
            var value = Observation.valueOf(observation.asString());
            if (!ref.asString().equals(boundRef) || lookup(ref.asString()) == null) {
                return error("UNKNOWN_CANDIDATE");
            }
            String critiqueRef = "q_" + UUID.randomUUID();
            var feedback = new CritiqueFeedback(ref.asString(), value);
            critiques.put(critiqueRef, feedback);
            return SingleAgentTools.JSON.writeValueAsString(Map.of("code", "OK", CANDIDATE_REF, ref.asString(),
                    "observation", observation.asString(), "critiqueRef", critiqueRef));
        } catch (RuntimeException invalid) {
            return error("INVALID_ARGUMENTS");
        }
    }
    private static String error(String code) {
        return SingleAgentTools.JSON.writeValueAsString(Map.of("code", code));
    }
}
