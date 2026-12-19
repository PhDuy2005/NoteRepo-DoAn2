package com.uit.se.doan2.edumate.planning.provider;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import com.uit.se.doan2.edumate.planning.engine.PlanningSnapshot;
import com.uit.se.doan2.edumate.planning.trace.TraceRecorder;
import com.uit.se.doan2.edumate.planning.trace.TraceVersions;

class PlanningProviderCorpusTest {
    @Test
    void measureProviderBudget() {
        String name = System.getenv("W6_CORPUS_PROVIDER");
        Assumptions.assumeTrue(name != null && !name.isBlank());
        measure(name);
    }

    private void measure(String name) {
        boolean ollama = name.equals("ollama");
        String url = System.getenv(ollama ? "OLLAMA_BASE_URL" : "OPENAI_BASE_URL");
        String model = System.getenv(ollama ? "OLLAMA_MODEL" : "OPENAI_MODEL");
        String key = ollama ? "" : System.getenv("OPENAI_API_KEY");
        LocalDate week = LocalDate.of(2026, 12, 14);
        for (String scenario : List.of("normal", "overload", "failure")) {
            measureScenario(name, url, model, key, week, scenario);
        }
    }

    private void measureScenario(String name, String url, String model, String key,
            LocalDate week, String scenario) {
            for (int n = 0; n < 3; n++) {
                List<PlanningSnapshot.TaskDemand> tasks = new ArrayList<>();
                int count = scenario.equals("overload") ? 8 : 1;
                for (int i = 0; i < count; i++) {
                    tasks.add(
                            new PlanningSnapshot.TaskDemand(
                                    i + 1,
                                    1,
                                    week.plusDays(3).atStartOfDay(),
                                    1,
                                    scenario.equals("overload") ? 600 : 60,
                                    0));
                }
                var snap =
                        new PlanningSnapshot(
                                1,
                                week,
                                week.atStartOfDay(),
                                ZoneOffset.UTC,
                                "v1",
                                180,
                                60,
                                "MORNING",
                                List.of(),
                                tasks,
                                List.of());
                var provider =
                        new PlanningProvider(
                                name,
                                scenario.equals("failure") ? "http://127.0.0.1:1/v1" : url,
                                model,
                                key);
                long start = System.nanoTime();
                String outcome;
                try {
                    outcome = generate(provider, snap, model, scenario).provenance();
                } catch (IllegalStateException failure) {
                    outcome = "FAILED";
                }
                long ms =
                        java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(
                                System.nanoTime() - start);
                System.out.println(
                        "W6_SAMPLE provider="
                                + name
                                + " model="
                                + model
                                + " scenario="
                                + scenario
                                + " sample="
                                + n
                                + " elapsedMs="
                                + ms
                                + " provenance="
                                + outcome
                                + " rules=v1 budgetMs=12000 promptVersion="
                                + PlanningProvider.PROMPT_VERSION
                                + " promptHash="
                                + PlanningProvider.promptHash());
            }
    }

    private PlanningProvider.Result generate(
            PlanningProvider provider, PlanningSnapshot snap, String model, String scenario) {
        String traceDirectory = System.getenv("W6_CORPUS_TRACE_DIRECTORY");
        if (traceDirectory == null || traceDirectory.isBlank()) {
            return provider.generate(snap, Instant.now().plusSeconds(12));
        }
        var recorder = new TraceRecorder(true, traceDirectory, Duration.ofHours(1));
        provider.setTraceRecorder(recorder);
        var context = recorder.start(new TraceVersions(PlanningProvider.promptHash(), null, model), scenario);
        return provider.generate(snap, Instant.now().plusSeconds(12), context);
    }
}
