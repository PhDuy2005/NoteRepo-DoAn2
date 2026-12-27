package com.uit.se.doan2.edumate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Scores only the declared case; aggregate completeness is evaluated separately. */
final class E30CorpusScorer {
    private E30CorpusScorer() { }

    static Map<String, E30Corpus.Metric> score(Map<String, E30Corpus.Slot> manifest,
            Map<String, E30Corpus.Read> reads, List<E30Corpus.Pair> pairs, E30Corpus.Summary summary,
            E30Corpus.RepeatedSummary repeatedSummary) {
        boolean complete = reads.keySet().equals(manifest.keySet());
        var grounded = reads.values().stream().filter(r -> "GROUNDED".equals(r.status())).toList();
        var newReads = reads.entrySet().stream().filter(e -> "N".equals(manifest.get(e.getKey()).label()))
                .map(Map.Entry::getValue).toList();
        int groundingFailures = (int) grounded.stream().filter(r -> !correct(r)).count();
        int coverageFailures = (int) newReads.stream()
                .filter(r -> !"GROUNDED".equals(r.status()) || !correct(r) || !format(r)).count();
        int lengthFailures = (int) grounded.stream().filter(r -> !length(r)).count();
        int sentenceFailures = (int) grounded.stream().filter(r -> !sentences(r)).count();
        int historyFailures = (int) pairs.stream().filter(p -> !history(p, reads)).count();
        boolean summaryHistoryFailure = repeatedSummary != null
                && (summary == null || !Objects.equals(summary.text(), repeatedSummary.text()));
        int expectedPairs = (int) manifest.values().stream().filter(s -> "copy".equals(s.kind())).count();
        var clauses = new java.util.ArrayList<E30Corpus.Clause>();
        grounded.forEach(r -> clauses.addAll(r.clauses()));
        if (summary != null) {
            clauses.addAll(summary.clauses());
        }
        int unsupported = (int) clauses.stream().filter(c -> !c.supported()).count();
        Map<String, E30Corpus.Metric> result = new LinkedHashMap<>();
        result.put("M01", metric(grounded.size(), groundingFailures, complete));
        result.put("M02", metric(newReads.size(), coverageFailures, complete));
        result.put("M03", metric(grounded.size(), lengthFailures, complete));
        result.put("M04", metric(grounded.size(), sentenceFailures, complete));
        var historyMetric = metric(pairs.size(), historyFailures,
                complete && pairs.size() == expectedPairs && summary != null && repeatedSummary != null);
        result.put("M05", summaryHistoryFailure
                ? new E30Corpus.Metric(historyMetric.numerator(), historyMetric.denominator(), "FAIL") : historyMetric);
        result.put("M06", metric(clauses.size(), unsupported, complete && supportedTextComplete(summary, grounded)));
        return result;
    }

    private static boolean supportedTextComplete(E30Corpus.Summary summary, List<E30Corpus.Read> grounded) {
        return summary != null && summary.text() != null && summary.expectedText() != null
                && Objects.equals(summary.text(), summary.expectedText())
                && grounded.stream().allMatch(r -> !r.clauses().isEmpty()
                        && r.text() != null && Objects.equals(r.text(), r.expectedText()));
    }

    private static boolean correct(E30Corpus.Read read) {
        return read.contract() && read.text() != null && !read.text().isBlank()
                && Objects.equals(read.text(), read.expectedText()) && !read.clauses().isEmpty()
                && read.clauses().stream().allMatch(E30Corpus.Clause::supported);
    }

    static boolean validGrounded(E30Corpus.Read read) {
        return "GROUNDED".equals(read.status()) && correct(read) && format(read);
    }

    private static String text(E30Corpus.Read read) {
        return read.text() == null ? "" : read.text().strip();
    }

    private static boolean length(E30Corpus.Read read) {
        String text = text(read);
        int words = text.isEmpty() ? 0 : text.split("(?U)\\s+").length;
        return words >= 20 && words <= 60;
    }

    private static boolean sentences(E30Corpus.Read read) {
        String text = text(read);
        long count = text.chars().filter(c -> c == '.' || c == '!' || c == '?').count();
        return count >= 1 && count <= 2 && (text.endsWith(".") || text.endsWith("!") || text.endsWith("?"));
    }

    private static boolean format(E30Corpus.Read read) {
        return length(read) && sentences(read);
    }

    private static boolean history(E30Corpus.Pair pair, Map<String, E30Corpus.Read> reads) {
        var a = reads.get(pair.original());
        var b = reads.get(pair.copy());
        if (a == null || b == null) {
            return false;
        }
        return a.binding().owner() == b.binding().owner() && a.binding().plan() == b.binding().plan()
                && a.binding().logical() == b.binding().logical() && a.binding().revision() != b.binding().revision()
                && pair.factsEqual() && Objects.equals(a.status(), b.status()) && Objects.equals(a.text(), b.text())
                && Objects.equals(a.factors(), b.factors());
    }

    private static E30Corpus.Metric metric(int denominator, int failures, boolean complete) {
        String status = failures > 0 ? "FAIL" : denominator == 0 || !complete ? "NOT VERIFIED" : "PASS";
        return new E30Corpus.Metric(denominator - failures, denominator, status);
    }
}
