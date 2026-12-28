package com.uit.se.doan2.edumate.planning.provider;

import java.io.IOException;
import java.net.Proxy;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.Buffer;
import okio.BufferedSink;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;

/** Evaluation-only binding of a logical Java model turn to a campaign dispatch ID. */
final class W11CampaignCaller implements Supplier<OpenAiHttpClientBuilderCustomizer> {
    private final HttpUrl proxy;
    private final String campaign;
    private final String attempt;
    private final Consumer<String> issued;
    private final ConcurrentLinkedQueue<Map<String, String>> tools;

    W11CampaignCaller(String endpoint, String campaign, String attempt, Consumer<String> issued) {
        this(endpoint, campaign, attempt, issued, null);
    }

    W11CampaignCaller(String endpoint, String campaign, String attempt, Consumer<String> issued,
            ConcurrentLinkedQueue<Map<String, String>> tools) {
        this.tools = tools;
        this.proxy = HttpUrl.get(endpoint + "/chat/completions");
        this.campaign = campaign;
        this.attempt = attempt;
        this.issued = issued;
    }

    @Override
    public OpenAiHttpClientBuilderCustomizer get() {
        String dispatchId = UUID.randomUUID().toString();
        var sent = new AtomicBoolean();
        return builder -> builder.proxy(Proxy.NO_PROXY).interceptor(chain -> {
            var request = chain.request();
            if (!"POST".equals(request.method()) || !proxy.equals(request.url()) || request.body() == null) {
                throw new IOException("Campaign route mismatch");
            }
            if (!sent.compareAndSet(false, true)) {
                throw new IOException("Campaign dispatch already attempted");
            }
            issued.accept(dispatchId);
            if (tools != null) {
                var buffer = new Buffer();
                request.body().writeTo(buffer);
                var body = SingleAgentTools.JSON.readTree(buffer.readUtf8());
                body.path("messages").valueStream().filter(m -> "tool".equals(m.path("role").asString()))
                        .forEach(m -> record("returned", m.path("tool_call_id").asString(), ""));
            }
            var response = chain.proceed(request.newBuilder()
                    .header("x-campaign", campaign)
                    .header("x-phase", "T06-OPENAI")
                    .header("x-attempt", attempt)
                    .header("x-dispatch-id", dispatchId)
                    .method("POST", oneShot(request.body()))
                    .build());
            if (tools != null && response.isSuccessful()) {
                var body = SingleAgentTools.JSON.readTree(response.peekBody(2_000_000).string());
                body.path("choices").valueStream().forEach(choice -> choice.path("message").path("tool_calls")
                        .valueStream().forEach(call -> record("issued", call.path("id").asString(),
                                call.path("function").path("name").asString())));
            }
            return response;
        });
    }

    private void record(String kind, String id, String name) {
        if (id.matches("[A-Za-z0-9_-]{1,128}")
                && (name.isEmpty() || List.of("validate_plan", "submit_plan", "read_demand", "read_capacity",
                        "read_baseline").contains(name))) {
            tools.add(Map.of("kind", kind, "id", id, "tool", name));
        }
    }

    private static RequestBody oneShot(RequestBody body) {
        return new RequestBody() {
            @Override
            public MediaType contentType() {
                return body.contentType();
            }

            @Override
            public long contentLength() throws IOException {
                return body.contentLength();
            }

            @Override
            public boolean isOneShot() {
                return true;
            }

            @Override
            public void writeTo(BufferedSink sink) throws IOException {
                body.writeTo(sink);
            }
        };
    }
}
