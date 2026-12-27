package com.uit.se.doan2.edumate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

class E30CorpusTest {
    private static final String FAIL = "FAIL";
    private static final String GROUNDED = "GROUNDED";
    private static final String M05 = "M05";
    private static final String TEXT = "Một hai ba bốn năm sáu bảy tám chín mười "
            + "một hai ba bốn năm sáu bảy tám chín mười.";
    private static final List<E30Corpus.Clause> SUPPORTED =
            List.of(new E30Corpus.Clause("duration", "fixture interval", true));

    @Test
    void missingEvidenceCannotPassAndCounterexampleWins() {
        var corpus = E30Corpus.open("WORKFLOW-GENERATE-SUCCESS");
        assertThat(corpus.score().get("M02").status()).isEqualTo("NOT VERIFIED");
        corpus.read("new-0", new E30Corpus.Binding(1, 2, 3, 4), "INSUFFICIENT_EVIDENCE",
                null, "[]", TEXT, false, List.of());
        assertThat(corpus.score().get("M02").status()).isEqualTo(FAIL);
        assertThat(corpus.score().get("M02").denominator()).isEqualTo(1);
        assertThat(corpus.score().get("M06").status()).isEqualTo("NOT VERIFIED");
    }

    @Test
    void canonicalReadsAndDeclaredLineageCannotBeDuplicatedOrRelabelled() {
        var corpus = E30Corpus.open("WORKFLOW-REPLAN-SUCCESS");
        var binding = new E30Corpus.Binding(1, 2, 3, 4);
        corpus.read("origin-0", binding, GROUNDED, TEXT, "[]", TEXT, true, SUPPORTED);
        assertThatThrownBy(() -> corpus.read("new-0", binding, GROUNDED, TEXT, "[]", TEXT, true, SUPPORTED))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> corpus.pair("origin-0", "copy-1", true))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> E30Corpus.open("DETERMINISTIC-GENERATE-FALLBACK"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void changedCopyFailsHistoryEvenWhenOtherSlotsAreMissing() {
        var corpus = E30Corpus.open("WORKFLOW-REPLAN-SUCCESS");
        corpus.read("origin-0", new E30Corpus.Binding(1, 2, 3, 4), GROUNDED, TEXT, "[]", TEXT, true, SUPPORTED);
        corpus.read("copy-0", new E30Corpus.Binding(1, 2, 5, 4), GROUNDED, TEXT, "[]", TEXT, true, SUPPORTED);
        corpus.pair("origin-0", "copy-0", false);
        assertThat(corpus.score().get(M05).status()).isEqualTo(FAIL);
    }

    @Test
    void emptyGroundedTextFailsAndMalformedLegacyIsNotCountedAsValid() {
        var corpus = E30Corpus.open("LEGACY-VALID");
        corpus.read("origin", new E30Corpus.Binding(1, 2, 3, 4), GROUNDED, "", "[]", "", true, SUPPORTED);
        assertThat(corpus.score().get("M01").status()).isEqualTo(FAIL);
        assertThat(corpus.legacyCounts()).containsEntry("grounded", 0).containsEntry("other", 1);
    }

    @Test
    void summaryCannotPassWhenActualTextDiffersFromOracle() {
        var corpus = E30Corpus.open("SUMMARY-TIED");
        corpus.summary(1, 2, 3, "different text", "expected text", SUPPORTED);
        assertThat(corpus.score().get("M06").status()).isEqualTo("NOT VERIFIED");
    }

    @Test
    void changedRepeatedSummaryFailsHistory() {
        var corpus = E30Corpus.open("SUMMARY-TIED");
        corpus.summary(1, 2, 3, "original", "original", SUPPORTED);
        corpus.repeatSummary(1, 2, 3, "changed");
        assertThat(corpus.score().get(M05).status()).isEqualTo(FAIL);
        assertThat(corpus.score().get(M05).denominator()).isZero();
    }

    @Test
    void historyNeedsRepeatedSummaryAndChecksItsBinding() {
        var corpus = E30Corpus.open("LEGACY-VALID");
        corpus.read("origin", new E30Corpus.Binding(1, 2, 3, 4), GROUNDED, TEXT, "[]", TEXT, true, SUPPORTED);
        corpus.read("copy", new E30Corpus.Binding(1, 2, 5, 4), GROUNDED, TEXT, "[]", TEXT, true, SUPPORTED);
        corpus.pair("origin", "copy", true);
        corpus.summary(1, 2, 3, "summary", "summary", SUPPORTED);
        assertThat(corpus.score().get(M05).status()).isEqualTo("NOT VERIFIED");
        assertThatThrownBy(() -> corpus.repeatSummary(1, 2, 5, "summary"))
                .isInstanceOf(IllegalArgumentException.class);
        corpus.repeatSummary(1, 2, 3, "summary");
        assertThat(corpus.score().get(M05).status()).isEqualTo("PASS");
        assertThat(corpus.score().get(M05).denominator()).isEqualTo(1);
    }

    @Test
    void changedSummaryFailsEvenWhenOtherSlotsAreMissing() {
        var corpus = E30Corpus.open("WORKFLOW-REPLAN-SUCCESS");
        corpus.summary(1, 2, 3, "original", "original", SUPPORTED);
        corpus.repeatSummary(1, 2, 3, "changed");
        assertThat(corpus.score().get(M05).status()).isEqualTo(FAIL);
    }

    @Test
    void malformedInsufficientLegacyIsCountedAsOther() {
        var corpus = E30Corpus.open("LEGACY-NULL");
        corpus.read("origin", new E30Corpus.Binding(1, 2, 3, 4), "INSUFFICIENT_EVIDENCE",
                "unexpected text", "[]", null, false, List.of());
        assertThat(corpus.legacyCounts()).containsEntry("insufficient", 0).containsEntry("other", 1);
    }
}
