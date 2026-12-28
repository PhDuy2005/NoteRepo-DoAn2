package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

import tools.jackson.databind.JsonNode;

final class W11CampaignProxyFixture implements AutoCloseable {
    private final Process process;
    private final BufferedReader output;
    private final PrintWriter controls;
    private final Path evidence;
    private final ConcurrentLinkedQueue<String> issued = new ConcurrentLinkedQueue<>();
    private final String attempt;
    private final String endpoint;

    W11CampaignProxyFixture(String root, String attempt, String strategy, int upstream, String model)
            throws IOException {
        this.attempt = attempt;
        var directory = Path.of(System.getenv("W11_DIR"));
        evidence = directory.resolve(attempt + "-campaign.json");
        process = new ProcessBuilder("node", Path.of(root, "scripts/w11-campaign/java-proxy.cjs").toString(),
                Integer.toString(upstream), attempt, strategy, model)
                .redirectError(directory.resolve(attempt + "-campaign.err").toFile()).start();
        output = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        controls = new PrintWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8), true);
        String address;
        try {
            address = output.readLine();
            if (address == null || !address.matches("[0-9]{1,5}")) {
                throw new IOException("Java campaign proxy did not publish its port");
            }
        } catch (IOException error) {
            close();
            throw error;
        }
        endpoint = "http://127.0.0.1:" + address + "/v1";
    }

    PlanningProvider provider(String model) {
        var caller = new W11CampaignCaller(endpoint, "java-loopback", attempt, issued::add);
        return new PlanningProvider("openai", endpoint, model, "fixture-only", "", "", 3, caller);
    }

    void verify(int expected, List<String> upstream) throws IOException {
        controls.println("report");
        String line = output.readLine();
        assertThat(line).isNotNull();
        var report = (tools.jackson.databind.node.ObjectNode) SingleAgentTools.JSON.readTree(line);
        report.set("javaIssued", SingleAgentTools.JSON.valueToTree(issued));
        report.set("upstreamReceived", SingleAgentTools.JSON.valueToTree(upstream));
        Files.writeString(evidence, SingleAgentTools.JSON.writeValueAsString(report));
        assertThat(issued).hasSize(expected).doesNotHaveDuplicates();
        assertThat(upstream).containsExactlyInAnyOrderElementsOf(issued);
        assertThat(report.path("ingress").valueStream().map(JsonNode::asString).toList())
                .containsExactlyInAnyOrderElementsOf(issued);
        assertThat(report.path("counts").path("campaign").asInt()).isEqualTo(expected);
        assertThat(report.path("counts").path("attempts").path(attempt).asInt()).isEqualTo(expected);
        assertThat(report.path("counts").path("phases").path("T06-OPENAI").asInt()).isEqualTo(expected);
        assertThat(report.path("counts").path("stopped").isNull()).isTrue();
        assertThat(report.path("current").path("campaign").path("usageUnknown").size()).isZero();
    }

    @Override
    public void close() {
        controls.close();
        try {
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException error) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
        }
    }
}
