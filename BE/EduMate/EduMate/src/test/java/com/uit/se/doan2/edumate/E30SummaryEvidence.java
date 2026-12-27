package com.uit.se.doan2.edumate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import tools.jackson.databind.ObjectMapper;

/** Raw D6 observations, including explicit JSON nulls, recorded before assertions. */
public final class E30SummaryEvidence {
    private E30SummaryEvidence() { }

    record Oracle(String text, String source, String... claims) {
        java.util.List<E30Corpus.Clause> clauses(String actual) {
            return java.util.Arrays.stream(claims)
                    .map(name -> new E30Corpus.Clause(name, source, text.equals(actual))).toList();
        }
    }

    // Expected literals and atomic claims from the fixture inputs, independent of the renderer and live tasks.
    static Oracle history(String id) {
        String near = " Có 1 phiên kết thúc trong vòng 24 giờ trước hạn nộp.";
        String two = "Tuần này bạn có 120 phút học trong 2 phiên trải trên 1 ngày."
                + " Công việc này được chia thành 2 phiên.";
        String base = "16 Dec, one task at 10:00 and 11:15 UTC, 60 min each";
        if (id.startsWith("F08-")) {
            return new Oracle("Tuần này bạn dành 60 phút cho một phiên học vào thứ Bảy." + near,
                    "overlapHistory: Oct 31 New York, 60 min, ends 14/16/18Z before Nov 1 05:30/06:30Z",
                    "60 minutes", "one session", "Saturday", "one end within 24h");
        }
        return switch (id) {
            case "LEGACY-VALID" -> new Oracle(two + near, base + ", kept deadline = end + 120 min",
                    "120 minutes", "two sessions", "one day", "same task twice", "one end within 24h");
            case "LEGACY-NULL", "LEGACY-INCOMPLETE", "LEGACY-MISMATCH", "T04-V1-HISTORY" ->
                    new Oracle(two, base, "120 minutes", "two sessions", "one day", "same task twice");
            case "T04-MIXED-HISTORY", "T04-LEGACY-HISTORY" ->
                    new Oracle("Tuần này bạn có 360 phút học trong 6 phiên trải trên 2 ngày."
                            + " Chủ nhật có nhiều giờ học nhất với 240 phút."
                            + " Công việc bắt đầu lúc 10:00 thứ Tư chiếm 120 phút trên tổng 360 phút,"
                            + " chia thành 2 phiên.",
                            base + ", UTC, seedInsufficient: four distinct 60 min tasks on Dec 20",
                            "360 minutes", "six sessions", "two days", "Sunday maximum", "240 minutes Sunday",
                            "top task starts Wednesday", "10:00 local", "120 task minutes", "360 total",
                            "two task sessions");
            default -> editHistory(id, base);
        };
    }

    private static Oracle editHistory(String id, String base) {
        return switch (id) {
            case "T03-AI", "T03-RULE_BASED", "T03-MANUAL" ->
                    new Oracle("Tuần này bạn dành 60 phút cho một phiên học vào thứ Sáu.",
                            "publishSource: 18 Dec 13:00-14:00 UTC", "60 minutes", "one session", "Friday");
            case "T03-EDITS" -> new Oracle("Tuần này bạn dành 30 phút cho một phiên học vào thứ Sáu.",
                    "shorten: 18 Dec 13:00-13:30 UTC", "30 minutes", "one session", "Friday");
            case "T03-DRAFT" -> new Oracle("Tuần này bạn có 120 phút học trong 2 phiên trải trên 2 ngày."
                    + " Có 2 ngày cùng có nhiều giờ học nhất, mỗi ngày 60 phút."
                    + " Công việc này được chia thành 2 phiên.",
                    "draft add: same task 16 Dec 18:00-19:00 and 19 Dec 13:00-14:00 UTC",
                    "120 minutes", "two sessions", "two days", "two days tied", "60 minutes each", "same task twice");
            case "MANUAL-ADD-PATCH-REPLACE" -> new Oracle(
                    "Tuần này bạn có 150 phút học trong 3 phiên trải trên 2 ngày."
                    + " Thứ Tư có nhiều giờ học nhất với 120 phút."
                    + " Công việc bắt đầu lúc 17:00 thứ Tư chiếm 120 phút trên tổng 150 phút, chia thành 2 phiên.",
                    base + ", UTC+7, add another task on Dec 20 14:00-14:30 UTC",
                    "150 minutes", "three sessions", "two days", "Wednesday maximum", "120 minutes Wednesday",
                    "top task starts Wednesday", "17:00 local", "120 task minutes", "150 total", "two task sessions");
            default -> throw new IllegalArgumentException(id);
        };
    }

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
