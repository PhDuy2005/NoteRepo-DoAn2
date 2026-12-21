package com.uit.se.doan2.edumate.planning.service;

import java.util.HashMap;
import java.util.Map;

import okhttp3.Call;

/** Access is serialized by the owning execution context. */
final class PlanningTransportCalls {
    private final Map<String, Call> calls = new HashMap<>();

    void register(String invocation, Call call) {
        calls.put(invocation, call);
    }

    void unregister(String invocation, Call call) {
        calls.remove(invocation, call);
    }

    void cancel(String invocation) {
        var call = calls.get(invocation);
        if (call != null) {
            call.cancel();
        }
    }

    void cancelAll() {
        calls.values().forEach(Call::cancel);
    }
}
