package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.openai.errors.OpenAIServiceException;

/**
 * Runs the same Java campaign HTTP binding inside the isolated caller
 * namespace.
 */
public final class W11CampaignIsolationProbe {
    private W11CampaignIsolationProbe() {
    }

    public static void main(String[] args) throws Exception {
        String host = args[0];
        var routes = Files.readAllLines(Path.of("/proc/net/route")).subList(1, 2);
        assertThat(routes.getFirst()).matches("^eth0\\s+(?!00000000)\\w+\\s+00000000\\s.*");
        assertThat(Files.readAllLines(Path.of("/proc/net/route"))).hasSize(2);
        var bypass = List.of(blocked("127.0.0.1"), blocked(host));
        var issued = new ArrayList<String>();
        String proxy = "http://" + host + ":19080/v1";
        var caller = new W11CampaignCaller(proxy, "isolated-offline", "E1-isolation-probe", issued::add);
        var dispatch = caller.get();
        var chat = PlanningProviderConfiguration.chat("openai", proxy, "loopback-model", "fixture-key",
                Instant.now().plusSeconds(8), null, "docker-probe", new AtomicReference<>(), dispatch);
        assertThatThrownBy(() -> chat.call("offline test"))
                .isInstanceOfSatisfying(OpenAIServiceException.class,
                        error -> assertThat(error.statusCode()).isEqualTo(503));
        assertThatThrownBy(() -> chat.call("offline test"))
                .hasRootCauseMessage("Campaign dispatch already attempted");
        assertThat(issued).hasSize(1);
        System.out.println(SingleAgentTools.JSON.writeValueAsString(Map.of(
                "event", "caller", "client", "java-sdk",
                "id", issued.getFirst(), "bypass", bypass, "defaultRoutes", 0,
                "expectedUpstreamPath", "/v1/chat/completions")));
    }

    private static Map<String, Object> blocked(String host) {
        assertThatThrownBy(() -> {
            try (var socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, 19081), 2000);
            }
        }).isInstanceOf(ConnectException.class);
        return Map.of("host", host, "port", 19081, "code", "ECONNREFUSED");
    }
}
