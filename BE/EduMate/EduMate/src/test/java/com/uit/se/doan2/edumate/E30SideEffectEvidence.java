package com.uit.se.doan2.edumate;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;

import tools.jackson.databind.ObjectMapper;

/**
 * Append observations before assertions, so a failed request remains evidence.
 */
final class E30SideEffectEvidence {
    private E30SideEffectEvidence() {
    }

    static synchronized void record(Map<String, Object> observation) throws IOException {
        String directory = System.getenv("E30_CAPTURE");
        if (directory == null || directory.isBlank()) {
            return;
        }
        Path target = Path.of(directory);
        if (!Files.isRegularFile(target.resolve("corpus-lock.json"))) {
            throw new IllegalStateException("Initialize E30 capture before recording side effects");
        }
        Files.writeString(target.resolve("side-effects.jsonl"),
                new ObjectMapper().writeValueAsString(observation) + System.lineSeparator(),
                StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
