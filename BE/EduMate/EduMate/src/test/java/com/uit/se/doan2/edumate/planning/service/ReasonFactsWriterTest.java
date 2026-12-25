package com.uit.se.doan2.edumate.planning.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class ReasonFactsWriterTest {
  @Test
  void keepsOriginalInstantAcrossDstOverlap() {
    var json =
        ReasonFactsWriter.create(
            "GENERATE",
            "AI",
            10,
            20,
            30,
            Instant.parse("2026-11-01T04:00:00Z"),
            Instant.parse("2026-11-01T04:30:00Z"),
            Instant.parse("2026-11-01T06:30:00Z"),
            ZoneId.of("America/New_York"),
            "ANY");
    var facts = new ObjectMapper().readTree(json);
    assertThat(facts.get("deadlineAt").asString()).isEqualTo("2026-11-01T06:30:00Z");
    assertThat(facts.get("minutesBeforeDeadline").asLong()).isEqualTo(120);
    assertThat(facts.get("zoneId").asString()).isEqualTo("America/New_York");
  }
}
