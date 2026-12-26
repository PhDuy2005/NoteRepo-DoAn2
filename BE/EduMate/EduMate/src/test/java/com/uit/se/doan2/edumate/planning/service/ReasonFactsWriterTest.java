package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.ObjectMapper;

class ReasonFactsWriterTest {
  @ParameterizedTest
  @CsvSource({
    "GENERATE,AI,05,60", "GENERATE,AI,06,120",
    "REPLAN,RULE_BASED,05,60", "REPLAN,RULE_BASED,06,120",
    "MANUAL_ADD,MANUAL,05,60", "MANUAL_ADD,MANUAL,06,120",
    "MANUAL_RESCHEDULE,MANUAL,05,60", "MANUAL_RESCHEDULE,MANUAL,06,120",
    "MANUAL_REPLACE,MANUAL,05,60", "MANUAL_REPLACE,MANUAL,06,120"
  })
  void keepsOriginalInstantAcrossDstOverlap(String mode, String source, String hour, long minutes) {
    String deadline = "2026-11-01T" + hour + ":30:00Z";
    var json =
        ReasonFactsWriter.create(
            mode,
            source,
            10,
            20,
            30,
            Instant.parse("2026-11-01T04:00:00Z"),
            Instant.parse("2026-11-01T04:30:00Z"),
            Instant.parse(deadline),
            ZoneId.of("America/New_York"),
            "ANY");
    var facts = new ObjectMapper().readTree(json);
    assertThat(facts.get("deadlineAt").asString()).isEqualTo(deadline);
    assertThat(facts.get("minutesBeforeDeadline").asLong()).isEqualTo(minutes);
    assertThat(facts.get("zoneId").asString()).isEqualTo("America/New_York");
  }
}
