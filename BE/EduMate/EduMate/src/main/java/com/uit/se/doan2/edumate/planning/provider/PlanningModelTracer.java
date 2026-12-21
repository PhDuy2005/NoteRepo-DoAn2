package com.uit.se.doan2.edumate.planning.provider;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatModel;

import com.uit.se.doan2.edumate.planning.service.PlanningExecutionContext;
import com.uit.se.doan2.edumate.planning.trace.TraceContext;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;

/** Observes one actual SDK invocation. */
final class PlanningModelTracer {
    private PlanningModelTracer() { }

    static String call(OpenAiChatModel chat, String input, String role, int attempt,
            TraceRecorder trace, TraceContext context, PlanningExecutionContext execution) {
        ChatResponse response = call(chat, new Prompt(new UserMessage(input)), role, attempt,
                trace, context, execution);
        return response.getResult() == null ? "" : response.getResult().getOutput().getText();
    }

    static ChatResponse call(OpenAiChatModel chat, Prompt prompt, String role, int attempt,
            TraceRecorder trace, TraceContext context, PlanningExecutionContext execution) {
        long started = System.nanoTime();
        try {
            var response = chat.call(prompt);
            recordUsage(execution, response);
            if (trace != null && context != null) {
                var data = metadata(role, attempt, started);
                addUsage(data, response);
                trace.record(context, "model_call", "success", data);
            }
            return response;
        } catch (RuntimeException failure) {
            if (trace != null && context != null) {
                var data = metadata(role, attempt, started);
                data.put("error", isTimeout(failure) ? "timeout" : "provider_error");
                data.put("tokens_in", null);
                data.put("tokens_out", null);
                trace.record(context, "model_call", "failed", data);
            }
            throw failure;
        }
    }

    private static void recordUsage(PlanningExecutionContext execution, ChatResponse response) {
        if (execution != null) {
            var usageData = new HashMap<String, Object>();
            addUsage(usageData, response);
            execution.recordTokens((Integer) usageData.get("tokens_in"), (Integer) usageData.get("tokens_out"));
        }
    }

    private static void addUsage(Map<String, Object> data, ChatResponse response) {
        try {
            var usage = response.getMetadata() == null ? null : response.getMetadata().getUsage();
            boolean available = usage != null && usage.getNativeUsage() != null;
            data.put("tokens_in", available ? usage.getPromptTokens() : null);
            data.put("tokens_out", available ? usage.getCompletionTokens() : null);
        } catch (RuntimeException ex) {
            java.util.logging.Logger.getLogger(PlanningModelTracer.class.getName())
                    .warning("Model usage metadata unavailable");
            data.put("tokens_in", null);
            data.put("tokens_out", null);
        }
    }

    private static Map<String, Object> metadata(String role, int attempt, long started) {
        var data = new HashMap<String, Object>();
        data.put("role", role.toLowerCase(Locale.ROOT));
        data.put("attempt", attempt);
        data.put("duration_ms", (System.nanoTime() - started) / 1000000);
        return data;
    }

    static boolean isTimeout(Throwable failure) {
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof java.util.concurrent.TimeoutException
                    || cause instanceof java.net.SocketTimeoutException
                    || cause instanceof java.net.http.HttpTimeoutException) {
                return true;
            }
            if (cause.equals(cause.getCause())) {
                break;
            }
        }
        return false;
    }
}
