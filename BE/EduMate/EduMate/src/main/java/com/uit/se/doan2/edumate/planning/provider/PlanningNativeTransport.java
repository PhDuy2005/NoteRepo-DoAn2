package com.uit.se.doan2.edumate.planning.provider;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.function.Supplier;

import okhttp3.Interceptor;
import okhttp3.Response;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.ai.tool.ToolCallback;
import tools.jackson.databind.JsonNode;

import com.uit.se.doan2.edumate.planning.domain.PlanningRunPolicy.AgentPolicy;
import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

/** One synchronous Spring AI native turn. The application owns all callback dispatch. */
final class PlanningNativeTransport {
    private static final String DEADLINE = "COMPUTE_DEADLINE";
    private static final String PROTOCOL = "PROTOCOL_ERROR";
    private static final String RESPONSE_LIMIT = "RESPONSE_LIMIT";

    record Turn(int step, ChatResponse response, String reason) { }

    private final String provider;
    private final String endpoint;
    private final String model;
    private final String key;
    private final Supplier<OpenAiHttpClientBuilderCustomizer> turnHttp;

    PlanningNativeTransport(String provider, String endpoint, String model, String key,
            Supplier<OpenAiHttpClientBuilderCustomizer> turnHttp) {
        this.provider = provider;
        this.endpoint = endpoint;
        this.model = model;
        this.key = key;
        this.turnHttp = turnHttp;
    }

    Turn call(List<Message> history, List<ToolCallback> tools,
            PlanningExecutionContext context, TraceRecorder trace) {
        return call(history, tools, context, trace, null);
    }

    Turn call(List<Message> history, List<ToolCallback> tools,
            PlanningExecutionContext context, TraceRecorder trace, String role) {
        return call(history, tools, context, trace, role, java.util.UUID.randomUUID().toString(), null);
    }

    Turn call(List<Message> history, List<ToolCallback> tools,
            PlanningExecutionContext context, TraceRecorder trace, String role, String invocation, String parent) {
        if (!context.computeOpen()) {
            return new Turn(0, null, DEADLINE);
        }
        int step = 0;
        try {
            var chat = model(tools, context, trace, role, invocation, parent);
            var prompt = new Prompt(List.copyOf(history));
            step = role == null ? context.tryStartAgentStep() : context.tryStartMultiStep();
            if (step == 0) {
                return new Turn(0, null, context.computeOpen() ? "STEP_LIMIT" : DEADLINE);
            }
            var response = PlanningModelTracer.call(chat, prompt, role == null ? "single_agent" : role, step,
                    trace, context.traceContext(), context);
            return new Turn(step, response, null);
        } catch (RuntimeException failure) {
            return new Turn(step, null, context.computeOpen() ? safeFailure(failure) : DEADLINE);
        }
    }

    private OpenAiChatModel model(List<ToolCallback> tools, PlanningExecutionContext context,
            TraceRecorder trace, String role, String invocation, String parent) {
        AgentPolicy policy = context.agentPolicy();
        var options = PlanningProviderConfiguration.options(
                provider, endpoint, model, key, context.remainingComputeTime())
                .n(1).toolChoice("auto").parallelToolCalls(false).replayReasoningContent(false)
                .maxTokens(policy.maxOutputTokens()).toolCallbacks(tools).build();
        return OpenAiChatModel.builder().options(options)
                .httpClientBuilderCustomizer(builder -> {
                    turnHttp.get().customize(builder);
                    builder.maxIdleConnections(0).keepAliveDuration(Duration.ofSeconds(1))
                            .interceptor(chain -> exchange(chain, context, policy, trace, role, invocation, parent));
                })
                .build();
    }

    private static Response exchange(Interceptor.Chain chain, PlanningExecutionContext context, AgentPolicy policy,
            TraceRecorder trace, String role, String invocation, String parent)
            throws IOException {
        var request = chain.request();
        validateRequest(request, policy, context);
        var call = chain.call();
        if (!context.registerTransport(invocation, call)) {
            throw new Rejection(DEADLINE);
        }
        long start = System.nanoTime();
        var metadata = new java.util.HashMap<String, Object>();
        metadata.put("role", role == null ? "single_agent" : role);
        metadata.put("invocation_id", invocation);
        if (parent != null) {
            metadata.put("parent_id", parent);
        }
        metadata.put("start_ns", start);
        Response response = null;
        try {
            response = chain.proceed(request);
            inspect(response, policy, role == null);
            finishSpan(trace, context, metadata, "completed");
            return response;
        } catch (IOException | RuntimeException failure) {
            if (response != null) {
                response.close();
            }
            finishSpan(trace, context, metadata, "failed");
            throw failure;
        } finally {
            context.unregisterTransport(invocation, call);
        }
    }

    private static void validateRequest(okhttp3.Request request, AgentPolicy policy,
            PlanningExecutionContext context) throws IOException {
        if (request.body() == null || request.body().contentLength() < 0
                || request.body().contentLength() > policy.maxHistoryBytes()) {
            throw new Rejection("HISTORY_LIMIT");
        }
        if (!context.computeOpen()) {
            throw new Rejection(DEADLINE);
        }
    }

    private static void finishSpan(TraceRecorder trace, PlanningExecutionContext context,
            java.util.Map<String, Object> metadata, String status) {
        metadata.put("end_ns", System.nanoTime());
        if (trace != null) {
            trace.record(context.traceContext(), "transport_span", status, metadata);
        }
    }

    private static void inspect(Response response, AgentPolicy policy, boolean singleAgent) throws IOException {
        int limit = policy.maxResponseBytes();
        if (response.body() == null || response.body().contentLength() > limit) {
            throw new Rejection(RESPONSE_LIMIT);
        }
        byte[] body = response.peekBody((long) limit + 1).bytes();
        if (body.length > limit) {
            throw new Rejection(RESPONSE_LIMIT);
        }
        if (response.isSuccessful()) {
            requireSingleNativeCall(body, singleAgent && response.code() == 200);
        }
    }

    // Spring AI ignores SDK tool variants it does not understand. Check the full batch before that filtering.
    private static void requireSingleNativeCall(byte[] body, boolean singleAgent) throws Rejection {
        JsonNode response;
        try {
            response = SingleAgentTools.JSON.readTree(body);
        } catch (RuntimeException malformed) {
            throw new Rejection(PROTOCOL);
        }
        JsonNode choice = singleChoice(response, singleAgent);
        var message = choice.path("message");
        var calls = message.path("tool_calls");
        if (singleAgent && emptyAssistantStop(choice, message, calls)) {
            throw new Rejection("EMPTY_NATIVE_RESPONSE");
        }
        if (!nativeEnvelope(choice, message, calls) || !nativeFunction(calls.get(0))) {
            throw new Rejection(PROTOCOL);
        }
    }

    private static JsonNode singleChoice(JsonNode response, boolean singleAgent) throws Rejection {
        var error = response.path("error");
        if (singleAgent && !error.isMissingNode() && !error.isNull()) {
            throw new Rejection(PROTOCOL);
        }
        var choices = response.path("choices");
        if (!choices.isArray() || choices.size() != 1) {
            throw new Rejection(PROTOCOL);
        }
        return choices.get(0);
    }

    private static boolean emptyAssistantStop(JsonNode choice, JsonNode message, JsonNode calls) {
        var content = message.path("content");
        var refusal = message.path("refusal");
        var legacy = message.path("function_call");
        return message.isObject() && "assistant".equals(message.path("role").asString())
                && "stop".equals(choice.path("finish_reason").asString())
                && (content.isMissingNode() || content.isNull()
                        || (content.isTextual() && content.asString().isEmpty()))
                && (calls.isMissingNode() || calls.isNull() || (calls.isArray() && calls.isEmpty()))
                && (refusal.isMissingNode() || refusal.isNull())
                && (legacy.isMissingNode() || legacy.isNull());
    }

    private static boolean nativeEnvelope(JsonNode choice, JsonNode message, JsonNode calls) {
        String finish = choice.path("finish_reason").asString();
        return calls.isArray() && calls.size() == 1 && "assistant".equals(message.path("role").asString())
                && ("tool_calls".equals(finish) || "stop".equals(finish));
    }

    private static boolean nativeFunction(JsonNode call) {
        JsonNode function = call.path("function");
        return "function".equals(call.path("type").asString()) && call.path("id").isTextual()
                && function.path("name").isTextual() && function.path("arguments").isTextual();
    }

    private static String safeFailure(RuntimeException failure) {
        Throwable cause = failure;
        for (int depth = 0; cause != null && depth < 16; depth++, cause = cause.getCause()) {
            if (cause instanceof Rejection rejection) {
                return rejection.getMessage();
            }
        }
        return PlanningModelTracer.isTimeout(failure) ? DEADLINE : "PROVIDER_FAILED";
    }

    private static final class Rejection extends IOException {
        Rejection(String reason) {
            super(reason);
        }
    }
}
