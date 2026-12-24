package com.uit.se.doan2.edumate.planning.provider;

import java.io.IOException;
import java.util.List;
import java.util.Map;

/** Loopback-only native-tool scripts used by production worker integration tests. */
public final class NativeReplanFixture implements AutoCloseable {
    private static final String CANDIDATE = "{\"allocations\":[{\"task\":\"t2\",\"start\":3660,\"end\":3720},"
            + "{\"task\":\"t1\",\"start\":3735,\"end\":3795}]}";
    private final SingleAgentHttpFixture fixture;

    public NativeReplanFixture(boolean multi) throws IOException {
        this(multi, false);
    }

    public NativeReplanFixture(boolean multi, boolean failAfterValidation) throws IOException {
        if (failAfterValidation) {
            fixture = new SingleAgentHttpFixture(List.of(
                    SingleAgentHttpFixture.turn("validate", SingleAgentHttpFixture.VALIDATE, CANDIDATE)));
        } else if (multi) {
            fixture = new SingleAgentHttpFixture(List.of(
                    SingleAgentHttpFixture.turn("delegate", "delegate", "{\"jobs\":[{\"role\":\"PLANNER\"}]}"),
                    SingleAgentHttpFixture.turn("validate", SingleAgentHttpFixture.VALIDATE, CANDIDATE),
                    request -> {
                        var last = SingleAgentHttpFixture.toolResult(request, request.path("messages").size() - 1);
                        var child = SingleAgentTools.JSON.readTree(last.path("results").get(0).asString());
                        String args = SingleAgentTools.JSON.writeValueAsString(
                                Map.of(SingleAgentHttpFixture.REF, child.path(SingleAgentHttpFixture.REF).asString()));
                        return SingleAgentHttpFixture.turn("submit", SingleAgentHttpFixture.SUBMIT, args)
                                .apply(request);
                    }));
        } else {
            fixture = new SingleAgentHttpFixture(List.of(
                    SingleAgentHttpFixture.turn("validate", SingleAgentHttpFixture.VALIDATE, CANDIDATE),
                    SingleAgentHttpFixture.submitFrom("submit", 3)));
        }
    }

    public PlanningProvider provider() {
        return fixture.provider();
    }

    @Override
    public void close() {
        fixture.close();
    }
}
