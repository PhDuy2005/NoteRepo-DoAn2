package com.uit.se.doan2.edumate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import tools.jackson.databind.ObjectMapper;

/** Raw D6 observations, including explicit JSON nulls, recorded before assertions. */
public final class E30SummaryEvidence {
    private E30SummaryEvidence() { }

    public static void record(String scenario, Object observation) throws IOException {
        String directory = System.getenv("E30_CAPTURE");
        if (directory != null && !directory.isBlank()) {
            Path root = Path.of(directory);
            if (!Files.isRegularFile(root.resolve("corpus-lock.json"))) {
                throw new IllegalStateException("Missing E30 lock");
            }
            Files.writeString(root.resolve("d6-" + scenario + ".json"),
                    new ObjectMapper().writeValueAsString(observation), StandardOpenOption.CREATE_NEW);
        }
    }
}
