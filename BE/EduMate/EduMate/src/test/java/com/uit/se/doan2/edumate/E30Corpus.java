package com.uit.se.doan2.edumate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tools.jackson.databind.ObjectMapper;

import com.uit.se.doan2.edumate.planning.service.PlanningQueryService;

/** A predeclared test corpus. Missing cases and slots remain visible, not inferred from facts. */
final class E30Corpus {
    private static final String ORIGINAL = "original";
    private static final String COPY = "copy";
    record Binding(long owner, long plan, long revision, long logical) {
        Binding {
            if (owner <= 0 || plan <= 0 || revision <= 0 || logical <= 0) {
                throw new IllegalArgumentException("invalid read binding");
            }
        }
    }

    record Clause(String name, String evidence, boolean supported) { }
    record Slot(String label, String decision, String kind, String writer, String mode, String outcome) { }
    record Read(Binding binding, String status, String text, String factors, String expectedText,
            boolean contract, List<Clause> clauses) { }
    record Pair(String original, String copy, boolean factsEqual) { }
    record Summary(long owner, long plan, long revision, String text, String expectedText, List<Clause> clauses) { }
    record RepeatedSummary(long owner, long plan, long revision, String text) { }
    record Metric(int numerator, int denominator, String status) { }

    private final String caseId;
    private final Map<String, Slot> manifest;
    private final Map<String, Read> reads = new LinkedHashMap<>();
    private final List<Pair> pairs = new ArrayList<>();
    private Summary summary;
    private RepeatedSummary repeatedSummary;

    E30Corpus(String caseId, Map<String, Slot> manifest) {
        this.caseId = caseId;
        this.manifest = Map.copyOf(manifest);
    }

    static E30Corpus open(String caseId) {
        return E30CorpusManifest.open(caseId);
    }

    void read(String slot, Binding binding, String status, String text, String factors,
            String expectedText, boolean contract, List<Clause> clauses) {
        if (!manifest.containsKey(slot) || reads.containsKey(slot)) {
            throw new IllegalArgumentException("unknown or duplicate slot: " + slot);
        }
        if (reads.values().stream().anyMatch(read -> read.binding().equals(binding))) {
            throw new IllegalArgumentException("duplicate canonical read: " + binding);
        }
        reads.put(slot, new Read(binding, status, text, factors, expectedText, contract, List.copyOf(clauses)));
    }

    void pair(String original, String copy, boolean factsEqual) {
        Slot first = manifest.get(original);
        Slot second = manifest.get(copy);
        if (first == null || second == null || !ORIGINAL.equals(first.kind())
                || !COPY.equals(second.kind()) || !first.decision().equals(second.decision())
                || pairs.stream().anyMatch(pair -> pair.copy().equals(copy))) {
            throw new IllegalArgumentException("invalid or duplicate history pair");
        }
        pairs.add(new Pair(original, copy, factsEqual));
    }

    void observeSummary(PlanningQueryService queries, String slot) {
        var key = reads.get(slot).binding();
        var first = revision(queries, key);
        var oracle = E30SummaryEvidence.history(caseId);
        String text = first.weeklyStrategySummary();
        summary(key.owner(), key.plan(), key.revision(), text, oracle.text(), oracle.clauses(text));
        if (!pairs.isEmpty()) {
            var repeat = revision(queries, key);
            repeatSummary(key.owner(), repeat.planId(), repeat.revisionId(), repeat.weeklyStrategySummary());
        }
    }

    private static PlanningQueryService.Revision revision(PlanningQueryService queries, Binding key) {
        var view = (PlanningQueryService.Revision) queries.revision(key.owner(), key.plan(), key.revision()).body();
        if (view.planId() != key.plan() || view.revisionId() != key.revision()) {
            throw new IllegalStateException("Unexpected summary revision");
        }
        return view;
    }

    void summary(long owner, long plan, long revision, String text, String expectedText, List<Clause> clauses) {
        if (summary != null || owner <= 0 || plan <= 0 || revision <= 0 || clauses.isEmpty()) {
            throw new IllegalArgumentException("invalid or duplicate summary");
        }
        summary = new Summary(owner, plan, revision, text, expectedText, List.copyOf(clauses));
    }

    void repeatSummary(long owner, long plan, long revision, String text) {
        if (summary == null || repeatedSummary != null || text == null
                || owner != summary.owner() || plan != summary.plan() || revision != summary.revision()) {
            throw new IllegalArgumentException("invalid or duplicate repeated summary");
        }
        repeatedSummary = new RepeatedSummary(owner, plan, revision, text);
    }

    Map<String, Metric> score() {
        return E30CorpusScorer.score(manifest, reads, pairs, summary, repeatedSummary);
    }

    Map<String, Integer> legacyCounts() {
        int total = 0;
        int insufficient = 0;
        int grounded = 0;
        for (var entry : reads.entrySet()) {
            if ("L".equals(manifest.get(entry.getKey()).label())) {
                total++;
                if ("INSUFFICIENT_EVIDENCE".equals(entry.getValue().status())
                        && entry.getValue().contract() && entry.getValue().text() == null) {
                    insufficient++;
                } else if (E30CorpusScorer.validGrounded(entry.getValue())) {
                    grounded++;
                }
            }
        }
        return Map.of("total", total, "insufficient", insufficient, "grounded", grounded,
                "other", total - insufficient - grounded);
    }

    void save(ObjectMapper mapper) throws IOException {
        save(mapper, Map.of());
    }

    void save(ObjectMapper mapper, Map<String, ?> evidence) throws IOException {
        String directory = System.getenv("E30_CAPTURE");
        if (directory == null || directory.isBlank()) {
            return;
        }
        Path path = Path.of(directory);
        Files.createDirectories(path);
        Map<String, Object> artifact = new LinkedHashMap<>();
        artifact.put("caseId", caseId);
        artifact.put("manifest", manifest);
        if (!evidence.isEmpty()) {
            artifact.put("history", evidence);
        }
        artifact.put("reads", reads);
        artifact.put("pairs", pairs);
        artifact.put("summary", summary);
        artifact.put("repeatedSummary", repeatedSummary);
        artifact.put("metrics", score());
        artifact.put("legacy", legacyCounts());
        mapper.writeValue(path.resolve(caseId + "-corpus.json").toFile(), artifact);
    }
}
