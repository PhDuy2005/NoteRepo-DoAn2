package com.uit.se.doan2.edumate.planning.provider;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;

/** Run-local capabilities; all references remain scoped to this instance. */
final class MultiAgentTools {
    enum Role { PLANNER, CRITIC }
    private static final Set<String> OBSERVATIONS = Set.of("FRAGMENTATION", "PREFERENCE", "BALANCE", "NONE");
    private static final ToolDefinition CRITIQUE = ToolDefinition.builder().name("report_critique")
            .description("Report a structured observation about a verified candidate.")
            .inputSchema("{\"type\":\"object\",\"properties\":{\"candidateRef\":{\"type\":\"string\",\"maxLength\":38},"
                    + "\"observation\":{\"type\":\"string\",\"enum\":[\"FRAGMENTATION\",\"PREFERENCE\",\"BALANCE\","
                    + "\"NONE\"]}},\"required\":[\"candidateRef\",\"observation\"],\"additionalProperties\":false}")
            .build();
    private final SingleAgentTools planner;

    MultiAgentTools(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        planner = new SingleAgentTools(snapshot, context);
    }

    String userContext() {
        return planner.userContext();
    }

    PlanningEngine.Result lookup(String ref) {
        return planner.candidate(ref);
    }

    Map<String, Object> repairContext(String ref) {
        return planner.repairContext(ref);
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
            return planner.dispatchPlanner(tool, arguments, ordinal);
        }
        if (!CRITIQUE.name().equals(name)) {
            return error("TOOL_NOT_ALLOWED");
        }
        return critique(arguments, boundRef);
    }

    private String critique(String arguments, String boundRef) {
        try {
            var node = SingleAgentTools.JSON.readTree(arguments);
            PlanningProviderRows.exact(node, Set.of("candidateRef", "observation"));
            var ref = node.get("candidateRef");
            var observation = node.get("observation");
            if (!ref.isTextual() || ref.asString().length() > 38 || !observation.isTextual()
                    || !OBSERVATIONS.contains(observation.asString())) {
                return error("INVALID_ARGUMENTS");
            }
            if (!ref.asString().equals(boundRef) || lookup(ref.asString()) == null) {
                return error("UNKNOWN_CANDIDATE");
            }
            return SingleAgentTools.JSON.writeValueAsString(Map.of("code", "OK", "candidateRef", ref.asString(),
                    "observation", observation.asString()));
        } catch (RuntimeException invalid) {
            return error("INVALID_ARGUMENTS");
        }
    }
    private static String error(String code) {
        return SingleAgentTools.JSON.writeValueAsString(Map.of("code", code));
    }
}
