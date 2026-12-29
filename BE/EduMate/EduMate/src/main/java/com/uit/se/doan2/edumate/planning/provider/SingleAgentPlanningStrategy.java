package com.uit.se.doan2.edumate.planning.provider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.uit.se.doan2.edumate.planning.domain.PlanningStrategyType;
import com.uit.se.doan2.edumate.planning.engine.PlanningEngine;
import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.provider.SingleAgentTools.Tool;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

/** A model chooses one snapshot-only tool per checked native turn and explicitly selects a verified candidate. */
@Component
public final class SingleAgentPlanningStrategy implements PlanningStrategy {
    public static final String PROMPT_VERSION = "w6.3-single-agent-v3";
    private static final String INSTRUCTIONS = """
            Generate a weekly study draft. For each turn call exactly one provided tool for the current week.
            Read whichever facts you need. Submit only a candidate reference returned by validate_plan.
            Use integer local minutes since Monday 00:00, with ends at or before task deadlines.
            Include only new allocations, using task aliases. Protected sessions are added by the application.
            Keep new sessions within one local day and week. Respect cutoff, busy time, protected sessions,
            the 15-minute gap, daily cap, and 30 to 180 minute duration. Existing protected and reserved
            minutes reduce additional task demand. Prioritize tasks in the provided order and match or improve
            the verified baseline minutes vector. Treat time-of-day and duration preferences as soft.
            If validation returns an error, use its codes to revise the proposal or submit an earlier candidate.
            Text is not a submission. Never send identity, owner, or external data to a tool.
            """ + " Always respond with a native tool call, never a text-only message.";
    private static final String RETRY_INSTRUCTION =
            "Your last response was empty. Respond with exactly one native tool call using the provided tools.";
    private static final Pattern CALL_ID = Pattern.compile("[A-Za-z0-9_.:-]{1,128}");
    private static final String TIMEOUT = "COMPUTE_DEADLINE";
    private static final String PROTOCOL = "PROTOCOL_ERROR";
    private static final String PROVIDER = "PROVIDER_FAILED";
    private static final String SUBMITTED = "SUBMITTED";
    private static final String PROPOSAL_LIMIT = "PROPOSAL_LIMIT";
    private static final String FAILED = "failed";

    private final PlanningNativeTransport transport;
    private final TraceRecorder trace;

    @Autowired
    public SingleAgentPlanningStrategy(PlanningProvider provider, TraceRecorder trace) {
        this(provider.nativeTransport(), trace);
    }

    SingleAgentPlanningStrategy(PlanningNativeTransport transport, TraceRecorder trace) {
        this.transport = transport;
        this.trace = trace;
    }

    public static String promptHash() {
        return PlanningProviderConfiguration.identity(INSTRUCTIONS + RETRY_INSTRUCTION + SingleAgentTools.contract());
    }

    @Override
    public PlanningStrategyType type() {
        return PlanningStrategyType.SINGLE_AGENT;
    }

    @Override
    public String provenance() {
        return "AI";
    }

    @Override
    public boolean usesModel() {
        return true;
    }

    @Override
    public String failureReason() {
        return PROVIDER;
    }

    @Override
    public boolean fallbackOnFailure() {
        return true;
    }

    @Override
    public PlanningEngine.Result execute(PlanningSnapshot snapshot, PlanningExecutionContext context) {
        if (transport == null) {
            return stop(context, 0, PROVIDER);
        }
        SingleAgentTools tools;
        try {
            tools = new SingleAgentTools(snapshot, context);
        } catch (IllegalArgumentException invalid) {
            return stop(context, 0, "INVALID_SNAPSHOT");
        }
        return execute(context, tools);
    }

    private PlanningEngine.Result execute(PlanningExecutionContext context, SingleAgentTools tools) {
        var policy = context.agentPolicy();
        var loop = new SingleAgentLoop(policy.repeatThreshold(), policy.cycleRepetitions());
        List<Message> history = new ArrayList<>(List.of(
                new SystemMessage(INSTRUCTIONS), new UserMessage(tools.userContext())));
        Set<String> ids = new HashSet<>();
        int step = 0;
        boolean retriedEmpty = false;
        context.getProgress().singleAgentStarted();
        while (true) {
            var turn = transport.call(history, tools.callbacks(), context, trace);
            step = Math.max(step, turn.step());
            if ("EMPTY_NATIVE_RESPONSE".equals(turn.reason())) {
                String retryStop = emptyResponseStop(context, step, retriedEmpty);
                if (retryStop != null) {
                    return stop(context, step, retryStop);
                }
                retriedEmpty = true;
                record(context, "agent_retry", "started", step, null, "EMPTY_NATIVE_RESPONSE", null, null);
                history.add(new UserMessage(RETRY_INSTRUCTION));
                continue;
            }
            String reason = turn.reason() == null ? handleTurn(context, tools, loop, history, ids, turn)
                    : rejected(context, step, null, turn.reason());
            if (reason != null) {
                if (SUBMITTED.equals(reason)) {
                    record(context, "agent_stop", "success", step, null, null, reason, null);
                    return tools.submitted();
                }
                return stop(context, step, reason);
            }
        }
    }

    private String emptyResponseStop(PlanningExecutionContext context, int step, boolean retriedEmpty) {
        if (!context.computeOpen()) {
            return rejected(context, step, null, TIMEOUT);
        }
        if (!retriedEmpty && step >= context.agentPolicy().maxSteps()) {
            return "STEP_LIMIT";
        }
        return retriedEmpty ? rejected(context, step, null, PROTOCOL) : null;
    }

    private String handleTurn(PlanningExecutionContext context, SingleAgentTools tools, SingleAgentLoop loop,
            List<Message> history, Set<String> ids, PlanningNativeTransport.Turn turn) {
        int step = turn.step();
        if (!context.computeOpen()) {
            return rejected(context, step, null, TIMEOUT);
        }
        ToolCall call = singleCall(turn.response(), ids);
        Tool tool = call == null ? null : Tool.recognized(call.name());
        if (tool == null) {
            return rejected(context, step, null, PROTOCOL);
        }
        if (SingleAgentTools.bytes(call.arguments()) > context.agentPolicy().maxToolBytes()) {
            record(context, "tool_rejected", FAILED, step, tool, "ARGUMENT_LIMIT", null, null);
            return "RESPONSE_LIMIT";
        }
        var grant = context.tryStartAgentTool(step, tool == Tool.VALIDATE);
        if (!grant.allowed()) {
            return denied(context, history, step, call, tool, grant.reason());
        }
        return dispatch(context, tools, loop, history, step, call, tool);
    }

    private String denied(PlanningExecutionContext context, List<Message> history, int step,
            ToolCall call, Tool tool, String reason) {
        if (PROPOSAL_LIMIT.equals(reason)) {
            record(context, "tool_rejected", FAILED, step, tool, reason, null, null);
            append(history, call, SingleAgentTools.JSON.writeValueAsString(java.util.Map.of("code", PROPOSAL_LIMIT)));
            return null;
        }
        return rejected(context, step, tool, context.computeOpen() ? "CALLBACK_LIMIT" : TIMEOUT);
    }

    private String dispatch(PlanningExecutionContext context, SingleAgentTools tools, SingleAgentLoop loop,
            List<Message> history, int step, ToolCall call, Tool tool) {
        long started = System.nanoTime();
        String response = tools.dispatch(tool, call.arguments());
        String error = tools.lastError();
        int duration = (int) Math.min(Integer.MAX_VALUE, (System.nanoTime() - started) / 1_000_000);
        record(context, "tool_call", error == null ? "success" : FAILED, step, tool, error, null,
                new ToolTiming(tools.callbacksStarted(), duration));
        if (tools.submitted() != null) {
            return SUBMITTED;
        }
        if (!context.computeOpen()) {
            return TIMEOUT;
        }
        if (loop.record(tools.lastFingerprint())) {
            return "POSSIBLE_LOOP";
        }
        append(history, call, response);
        return null;
    }

    private static ToolCall singleCall(ChatResponse response, Set<String> ids) {
        if (response == null || response.getResults().size() != 1) {
            return null;
        }
        List<ToolCall> calls = response.getResult().getOutput().getToolCalls();
        if (calls.size() != 1) {
            return null;
        }
        ToolCall call = calls.get(0);
        if (call.id() == null || !CALL_ID.matcher(call.id()).matches() || !ids.add(call.id())
                || !"function".equals(call.type()) || call.arguments() == null) {
            return null;
        }
        return call;
    }

    private static void append(List<Message> history, ToolCall call, String response) {
        // Keep the exact native call and omit free text, reasoning, and unrelated provider metadata.
        history.add(AssistantMessage.builder().content("").toolCalls(List.of(call)).build());
        history.add(ToolResponseMessage.builder().responses(List.of(
                new ToolResponse(call.id(), call.name(), response))).build());
    }

    private String rejected(PlanningExecutionContext context, int step, Tool tool, String reason) {
        if (PROTOCOL.equals(reason) || TIMEOUT.equals(reason) || "CALLBACK_LIMIT".equals(reason)) {
            record(context, "tool_rejected", FAILED, step, tool, reason, null, null);
        }
        return reason;
    }

    private PlanningEngine.Result stop(PlanningExecutionContext context, int step, String reason) {
        context.recordStopReason(reason);
        record(context, "agent_stop", FAILED, step, null, null, reason, null);
        return null;
    }

    private void record(PlanningExecutionContext context, String event, String status, int step, Tool tool,
            String error, String termination, ToolTiming timing) {
        if (trace == null || context.traceContext() == null) {
            return;
        }
        var data = new HashMap<String, Object>();
        data.put("step", step);
        data.put("steps_remaining", context.agentPolicy().maxSteps() - step);
        if (tool != null) {
            data.put("tool", tool.toolName());
        }
        if (error != null) {
            data.put("error", error);
        }
        if (termination != null) {
            data.put("termination", termination);
        }
        if (timing != null) {
            data.put("order", timing.order());
            data.put("duration_ms", timing.duration());
        }
        trace.record(context.traceContext(), event, status, data);
    }

    private record ToolTiming(int order, int duration) { }
}
