package com.uit.se.doan2.edumate.planning.provider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.tool.ToolCallback;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.MultiAgentPolicy;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy.Job;
import com.uit.se.doan2.edumate.planning.provider.MultiAgentTools.Role;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

/** Validates the whole supervisor batch before reserving resources. */
final class MultiAgentDelegationParser {
    private static final String ROLE = "role";
    private static final String CANDIDATE_REF = "candidateRef";
    private static final String ATTEMPT_REF = "attemptRef";
    private static final String CRITIQUE_REF = "critiqueRef";
    private MultiAgentDelegationParser() { }

    enum ArgumentProblem {
        INVALID_TOOL_ARGUMENTS("Copy any needed valid reference exactly from a tool result in the current run."),
        UNKNOWN_CANDIDATE_REF("Copy a verified candidateRef exactly from a tool result in the current run."),
        UNKNOWN_ATTEMPT_REF("For Planner repair, copy an attemptRef from a rejected validation in this run."),
        UNKNOWN_CRITIQUE_REF("For Planner repair, copy the critiqueRef returned for that candidateRef in this run."),
        PARALLEL_REFERENCE_REQUIRED("Copy the same verified candidateRef for one PLANNER and one CRITIC.");

        private final String hint;

        ArgumentProblem(String hint) {
            this.hint = hint;
        }

        String hint() {
            return hint;
        }
    }

    static final class InvalidReference extends IllegalArgumentException {
        private final ArgumentProblem problem;

        InvalidReference(ArgumentProblem problem) {
            this.problem = problem;
        }

        ArgumentProblem problem() {
            return problem;
        }
    }

    static final class RoleLimit extends RuntimeException {
        private final List<Job> jobs;

        RoleLimit(List<Job> jobs) {
            this.jobs = List.copyOf(jobs);
        }

        List<Job> jobs() {
            return jobs;
        }
    }

    static String invalidArguments(MultiAgentTools tools, ArgumentProblem problem) {
        String hint = tools.hasVerifiedCandidate() ? problem.hint()
                : "Delegate exactly one PLANNER job without references.";
        return SingleAgentTools.JSON.writeValueAsString(
                Map.of("code", "INVALID_ARGUMENTS", "reason", problem.name(), "hint", hint));
    }

    static PlanningEngine.Result candidateToSubmit(JsonNode args, MultiAgentTools tools) {
        PlanningProviderRows.exact(args, Set.of(CANDIDATE_REF));
        var ref = args.get(CANDIDATE_REF);
        var result = ref.isTextual() ? tools.lookup(ref.asString()) : null;
        if (result == null) {
            throw new InvalidReference(ArgumentProblem.UNKNOWN_CANDIDATE_REF);
        }
        return result;
    }

    static AssistantMessage.ToolCall next(PlanningNativeTransport transport, List<Message> history,
            List<ToolCallback> callbacks, PlanningExecutionContext context, TraceRecorder trace,
            String role, Set<String> ids, String invocation, String parent) {
        var turn = transport.call(history, callbacks, context, trace, role, invocation, parent);
        if (turn.reason() != null || turn.response() == null || turn.response().getResults().size() != 1) {
            recordFailure(turn.reason(), context, trace, role, invocation);
            return null;
        }
        var calls = turn.response().getResult().getOutput().getToolCalls();
        if (calls.size() != 1) {
            context.recordStopReason("PROTOCOL_ERROR");
            return null;
        }
        var call = calls.get(0);
        boolean admitted = validCall(call, callbacks, ids, context, turn.step());
        recordTool(trace, context, role, invocation, parent, call.name(), turn.step(), admitted);
        return admitted ? call : null;
    }

    private static void recordFailure(String cause, PlanningExecutionContext context, TraceRecorder trace,
            String role, String invocation) {
        String reason = cause == null ? "PROTOCOL_ERROR" : cause;
        context.recordStopReason(!"supervisor".equals(role) && "PROVIDER_FAILED".equals(reason)
                ? "DELEGATION_FAILED" : reason);
        if (trace != null && context.traceContext() != null) {
            trace.record(context.traceContext(), "agent_stop", "failed",
                    java.util.Map.of("role", role, "invocation_id", invocation, "error", reason));
        }
    }

    private static void recordTool(TraceRecorder trace, PlanningExecutionContext context, String role,
            String invocation, String parent, String tool, int step, boolean admitted) {
        if (trace == null || context.traceContext() == null) {
            return;
        }
        var data = new HashMap<String, Object>();
        data.put("role", role);
        data.put("invocation_id", invocation);
        if (parent != null) {
            data.put("parent_id", parent);
        }
        data.put("tool", tool);
        data.put("step", step);
        trace.record(context.traceContext(), admitted ? "tool_call" : "tool_rejected",
                admitted ? "started" : "rejected", data);
    }

    static boolean validCall(AssistantMessage.ToolCall call, List<ToolCallback> callbacks,
            Set<String> ids, PlanningExecutionContext context, int step) {
        if (!validEnvelope(call, callbacks, ids, context)) {
            context.recordStopReason("PROTOCOL_ERROR");
            return false;
        }
        var grant = context.tryStartMultiTool(step);
        if (!grant.allowed()) {
            context.recordStopReason("DEADLINE".equals(grant.reason()) ? "COMPUTE_DEADLINE" : grant.reason());
        }
        return grant.allowed();
    }

    private static boolean validEnvelope(AssistantMessage.ToolCall call, List<ToolCallback> callbacks,
            Set<String> ids, PlanningExecutionContext context) {
        return !(call.id() == null || !call.id().matches("[A-Za-z0-9_.:-]{1,128}") || !ids.add(call.id())
                || !"function".equals(call.type()) || call.arguments() == null
                || SingleAgentTools.bytes(call.arguments()) > context.agentPolicy().maxToolBytes()
                || callbacks.stream().noneMatch(c -> c.getToolDefinition().name().equals(call.name())));
    }

    static List<Job> parse(JsonNode args, MultiAgentTools tools, MultiAgentPolicy policy,
            int plannerCount, int criticCount) {
        PlanningProviderRows.exact(args, Set.of("jobs"));
        var jobs = args.get("jobs");
        if (!jobs.isArray() || jobs.isEmpty() || jobs.size() > 2) {
            throw new IllegalArgumentException();
        }
        List<Job> parsed = new ArrayList<>();
        for (var item : jobs) {
            var role = role(item);
            String ref = reference(item, role, tools);
            long previous = parsed.stream().filter(job -> job.role() == role).count();
            int count = role == Role.PLANNER ? plannerCount : criticCount;
            String critiqueRef = critiqueReference(item, role, ref, tools);
            parsed.add(new Job(role, ref, count + (int) previous + 1, critiqueRef));
        }
        validateBatch(parsed, policy);
        return parsed;
    }

    private static String critiqueReference(JsonNode item, Role role, String ref, MultiAgentTools tools) {
        if (!item.has(CRITIQUE_REF)) {
            return null;
        }
        var node = item.get(CRITIQUE_REF);
        if (!node.isTextual() || node.asString().length() > 38 || role != Role.PLANNER || ref == null
                || tools.critiqueContext(node.asString(), ref) == null) {
            throw new InvalidReference(ArgumentProblem.UNKNOWN_CRITIQUE_REF);
        }
        return node.asString();
    }

    private static Role role(JsonNode item) {
        Set<String> fields = item.has(CRITIQUE_REF) ? Set.of(ROLE, CANDIDATE_REF, CRITIQUE_REF)
                : item.has(CANDIDATE_REF) ? Set.of(ROLE, CANDIDATE_REF)
                : item.has(ATTEMPT_REF) ? Set.of(ROLE, ATTEMPT_REF) : Set.of(ROLE);
        PlanningProviderRows.exact(item, fields);
        return Role.valueOf(item.get(ROLE).asString());
    }

    private static String reference(JsonNode item, Role role, MultiAgentTools tools) {
        var node = item.has(CANDIDATE_REF) ? item.get(CANDIDATE_REF) : item.get(ATTEMPT_REF);
        var problem = item.has(ATTEMPT_REF) ? ArgumentProblem.UNKNOWN_ATTEMPT_REF
                : ArgumentProblem.UNKNOWN_CANDIDATE_REF;
        if (!validReferenceShape(node)) {
            throw new InvalidReference(problem);
        }
        String ref = node == null ? null : node.asString();
        if (!validReference(item, role, tools, ref)) {
            throw new InvalidReference(problem);
        }
        return ref;
    }

    private static boolean validReferenceShape(JsonNode node) {
        return node == null || node.isTextual() && node.asString().length() <= 38;
    }

    private static boolean validReference(JsonNode item, Role role, MultiAgentTools tools, String ref) {
        if (ref == null) {
            return role != Role.CRITIC;
        }
        if (tools.repairContext(ref) == null) {
            return false;
        }
        if (item.has(ATTEMPT_REF)) {
            return ref.startsWith("a_") && role == Role.PLANNER;
        }
        return tools.lookup(ref) != null;
    }

    private static void validateBatch(List<Job> jobs, MultiAgentPolicy policy) {
        if (jobs.size() == 2) {
            validatePair(jobs.get(0), jobs.get(1));
        }
        for (var job : jobs) {
            int maximum = job.role() == Role.PLANNER ? policy.maxPlannerDelegations() : policy.maxCriticDelegations();
            if (job.ordinal() > maximum) {
                throw new RoleLimit(jobs);
            }
        }
    }

    private static void validatePair(Job first, Job second) {
        if (first.role() == second.role() || first.ref() == null || !first.ref().equals(second.ref())) {
            throw new InvalidReference(ArgumentProblem.PARALLEL_REFERENCE_REQUIRED);
        }
    }
}
