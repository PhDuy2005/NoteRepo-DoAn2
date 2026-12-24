package com.uit.se.doan2.edumate.planning.provider;

import java.io.ByteArrayOutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** A real loopback HTTP peer that never sends a response and records client disconnect. */
public final class StalledReplanTransportFixture implements AutoCloseable {
    private final ServerSocket server;
    private final java.util.concurrent.ExecutorService executor = Executors.newSingleThreadExecutor();
    private final CountDownLatch received = new CountDownLatch(1);
    private final java.util.concurrent.Future<Boolean> closed;

    public StalledReplanTransportFixture() throws Exception {
        server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress());
        server.setSoTimeout(5000);
        closed = executor.submit(() -> {
            try (var socket = server.accept()) {
                socket.setSoTimeout(10000);
                var input = socket.getInputStream();
                var headers = new ByteArrayOutputStream();
                int current;
                while ((current = input.read()) != -1) {
                    headers.write(current);
                    if (headers.toString(StandardCharsets.ISO_8859_1).endsWith("\r\n\r\n")) {
                        break;
                    }
                    if (headers.size() > 32768) {
                        throw new IllegalStateException("request headers too large");
                    }
                }
                int length = 0;
                for (String line : headers.toString(StandardCharsets.ISO_8859_1).split("\r\n")) {
                    if (line.toLowerCase(Locale.ROOT).startsWith("content-length:")) {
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
    }

    public PlanningProvider provider() {
        return new PlanningProvider("openai", "http://127.0.0.1:" + server.getLocalPort() + "/v1",
                "test-model", "test-key");
    }

    public boolean received() throws InterruptedException {
        return received.await(10, TimeUnit.SECONDS);
    }

    public boolean disconnected() throws Exception {
        return closed.get(10, TimeUnit.SECONDS);
    }

    @Override
    public void close() throws Exception {
        server.close();
        executor.shutdownNow();
        executor.awaitTermination(10, TimeUnit.SECONDS);
    }
}
