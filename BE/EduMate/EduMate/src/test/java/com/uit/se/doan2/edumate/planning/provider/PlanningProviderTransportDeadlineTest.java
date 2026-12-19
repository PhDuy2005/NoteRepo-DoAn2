package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;

class PlanningProviderTransportDeadlineTest {
    @Test
    void nonresponsiveHttpPeerReleasesClientSocketAfterDeadline(@TempDir Path traceDir) throws Exception {
        try (var server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
                var executor = Executors.newSingleThreadExecutor()) {
            server.setSoTimeout(5000);
            var received = new CountDownLatch(1);
            var peerClosed = executor.submit(() -> {
                try (var socket = server.accept()) {
                    socket.setSoTimeout(7000);
                    InputStream input = socket.getInputStream();
                    var headers = new ByteArrayOutputStream();
                    int current;
                    while ((current = input.read()) != -1) {
                        headers.write(current);
                        String text = headers.toString(StandardCharsets.ISO_8859_1);
                        if (text.endsWith("\r\n\r\n")) {
                            break;
                        }
                        if (headers.size() > 32768) {
                            throw new IllegalStateException("request headers too large");
                        }
                    }
                    String text = headers.toString(StandardCharsets.ISO_8859_1);
                    int length = 0;
                    for (String line : text.split("\r\n")) {
                        if (line.toLowerCase(java.util.Locale.ROOT).startsWith("content-length:")) {
                            length = Integer.parseInt(line.substring(line.indexOf(':') + 1).trim());
                        }
                    }
                    if (length == 0 || input.readNBytes(length).length != length) {
                        throw new IllegalStateException("request body unavailable");
                    }
                    received.countDown();
                    return input.read() == -1;
                }
            });
            var week = LocalDate.of(2026, 12, 14);
            var snapshot = new PlanningSnapshot(1, week, week.atStartOfDay(), ZoneOffset.UTC,
                    "v1", 180, 60, "MORNING", List.of(), List.of(), List.of());
            var provider = new PlanningProvider("openai",
                    "http://127.0.0.1:" + server.getLocalPort() + "/v1", "test-model", "test-key");
            provider.setTraceRecorder(new com.uit.se.doan2.edumate.planning.trace.TraceRecorder(
                    true, traceDir.toString(), Duration.ofDays(1)));
            var context = provider.startTrace();
            long start = System.nanoTime();
            org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> provider.generate(snapshot, Instant.now().plusSeconds(2), context));
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            assertThat(received.await(1, TimeUnit.SECONDS)).as("real HTTP request reached peer").isTrue();
            assertThat(elapsed).as("two-second deadline plus two-second startup grace").isLessThan(4000);
            assertThat(peerClosed.get(5, TimeUnit.SECONDS)).as("peer observes client socket EOF").isTrue();
            var lines = Files.readAllLines(traceDir.resolve(context.id() + ".jsonl"));
            assertThat(lines.getFirst()).contains("model_call", "failed", "\"tokens_in\":null", "\"tokens_out\":null");
        }
    }
}
