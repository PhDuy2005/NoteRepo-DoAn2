package com.uit.se.doan2.edumate.planning.provider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.tool.ToolCallback;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.MultiAgentPolicy;
import com.uit.se.doan2.edumate.planning.provider.MultiAgentPlanningStrategy.Job;
import com.uit.se.doan2.edumate.planning.provider.MultiAgentTools.Role;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

/** Validates the whole supervisor batch before reserving resources. */
final class MultiAgentDelegationParser {
    private static final String ROLE = "role";
    private static final String CANDIDATE_REF = "candidateRef";
    private static final String ATTEMPT_REF = "attemptRef";
    private MultiAgentDelegationParser() { }

    static AssistantMessage.ToolCall next(PlanningNativeTransport transport, List<Message> history,
            List<ToolCallback> callbacks, PlanningExecutionContext context, TraceRecorder trace,
            String role, Set<String> ids, String invocation, String parent) {
        var turn = transport.call(history, callbacks, context, trace, role, invocation, parent);
        if (turn.reason() != null || turn.response() == null || turn.response().getResults().size() != 1) {
            return null;
        }
        var calls = turn.response().getResult().getOutput().getToolCalls();
        if (calls.size() != 1) {
            return null;
        }
        var call = calls.get(0);
        boolean admitted = validCall(call, callbacks, ids, context, turn.step());
        recordTool(trace, context, role, invocation, parent, call.name(), turn.step(), admitted);
        return admitted ? call : null;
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
        if (call.id() == null || !call.id().matches("[A-Za-z0-9_.:-]{1,128}") || !ids.add(call.id())
                || !"function".equals(call.type()) || call.arguments() == null
                || SingleAgentTools.bytes(call.arguments()) > context.agentPolicy().maxToolBytes()
                || callbacks.stream().noneMatch(c -> c.getToolDefinition().name().equals(call.name()))) {
            return false;
        }
        return context.tryStartMultiTool(step).allowed();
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
            parsed.add(new Job(role, ref, count + (int) previous + 1));
        }
        validateBatch(parsed, policy);
        return parsed;
    }

    private static Role role(JsonNode item) {
        Set<String> fields = item.has(CANDIDATE_REF) ? Set.of(ROLE, CANDIDATE_REF)
                : item.has(ATTEMPT_REF) ? Set.of(ROLE, ATTEMPT_REF) : Set.of(ROLE);
        PlanningProviderRows.exact(item, fields);
        return Role.valueOf(item.get(ROLE).asString());
    }

    private static String reference(JsonNode item, Role role, MultiAgentTools tools) {
        var node = item.has(CANDIDATE_REF) ? item.get(CANDIDATE_REF) : item.get(ATTEMPT_REF);
        if (node != null && (!node.isTextual() || node.asString().length() > 38)) {
            throw new IllegalArgumentException();
        }
        String ref = node == null ? null : node.asString();
        if (!validReference(item, role, tools, ref)) {
            throw new IllegalArgumentException();
        }
        return ref;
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
        for (var job : jobs) {
            int maximum = job.role() == Role.PLANNER ? policy.maxPlannerDelegations() : policy.maxCriticDelegations();
            if (job.ordinal() > maximum) {
                throw new IllegalArgumentException();
            }
        }
        if (jobs.size() == 2) {
            validatePair(jobs.get(0), jobs.get(1));
        }
    }

    private static void validatePair(Job first, Job second) {
        if (first.role() == second.role() || first.ref() == null || !first.ref().equals(second.ref())) {
            throw new IllegalArgumentException();
        }
    }
}
