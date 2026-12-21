package com.uit.se.doan2.edumate.planning.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class PlanningReviewTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void acceptsSoftIssuesAndGivesBoundedFeedbackForHardIssues() {
        var accepted = PlanningReview.evaluate(mapper.readTree(
                "{\"verdict\":\"ACCEPT\",\"issues\":[{\"code\":\"PREFERENCE\","
                        + "\"suggestionCode\":\"RECHECK\"}]}"));
        assertThat(accepted.approved()).isTrue();
        assertThat(accepted.feedback()).isEmpty();
        var rejected = PlanningReview.evaluate(mapper.readTree(
                "{\"verdict\":\"REVISE\",\"issues\":[{\"code\":\"DEADLINE\","
                        + "\"suggestionCode\":\"RESCHEDULE\"}]}"));
        assertThat(rejected.approved()).isFalse();
        assertThat(rejected.feedback()).isEqualTo("\nAI review opinion: revisit DEADLINE:RESCHEDULE.");
    }

    @Test
    void rejectsMalformedOrInconsistentReview() {
        for (String response : java.util.List.of(
                "{\"verdict\":\"REVISE\",\"issues\":[]}",
                "{\"verdict\":\"ACCEPT\",\"issues\":[{\"code\":\"CAP\",\"suggestionCode\":\"RECHECK\"}]}",
                "{\"verdict\":\"ACCEPT\",\"issues\":[],\"prose\":\"private\"}",
                "{\"verdict\":\"REVISE\",\"issues\":[{\"code\":\"private\",\"suggestionCode\":\"RECHECK\"}]}",
                "{\"verdict\":\"REVISE\",\"issues\":[{\"code\":\"CAP\",\"suggestionCode\":\"private\"}]}")) {
            assertThatThrownBy(() -> PlanningReview.evaluate(mapper.readTree(response)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
