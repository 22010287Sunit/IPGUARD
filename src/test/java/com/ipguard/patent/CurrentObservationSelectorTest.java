package com.ipguard.patent;

import com.ipguard.domain.patent.CurrentObservationSelector;
import com.ipguard.domain.patent.CurrentObservationSelector.MinState;
import com.ipguard.domain.patent.CurrentObservationSelector.Observation;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CurrentObservationSelectorTest {
    private static final Instant T0 = Instant.parse("2025-01-01T00:00:00Z");
    private final CurrentObservationSelector selector = new CurrentObservationSelector();

    @Test void selectsSingleVerifiedRow() {
        var result = selector.select(List.of(row(1, "Granted", "GRANTED", null, 1, 1, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(1);
        assertThat(result.competing()).isEmpty();
        assertThat(result.conflict()).isFalse();
        assertThat(result.fallback()).isFalse();
    }

    @Test void excludesSupersededRows() {
        var result = selector.select(List.of(
                row(2, "Expired", "EXPIRED", null, 2, 2, "VERIFIED", false),
                row(1, "Granted", "GRANTED", null, 1, 1, "VERIFIED", true)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(2);
        assertThat(result.competing()).isEmpty();
    }

    @Test void thresholdOnlySelectsVerifiedRowsWhenVerifiedRequested() {
        var result = selector.select(List.of(
                row(2, "Pending", null, null, 2, 2, "UNVERIFIED", false),
                row(1, "Granted", "GRANTED", null, 1, 1, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(1);
        assertThat(result.fallback()).isFalse();
        assertThat(result.competing()).isEmpty();
    }

    @Test void rejectedRowsNeverQualifyOrFallback() {
        var result = selector.select(List.of(
                row(2, "Rejected", null, null, 2, 2, "REJECTED", false),
                row(1, "Pending", null, null, 1, 1, "PENDING_REVIEW", false)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(1);
        assertThat(result.selected().verificationState()).isEqualTo("PENDING_REVIEW");
        assertThat(result.fallback()).isTrue();
    }

    @Test void tieBreaksByObservedThenEffectiveDateWithNullLastThenRecordedThenId() {
        var observed = selector.select(List.of(
                row(3, "C", null, LocalDate.of(2025, 1, 2), 3, 3, "VERIFIED", false),
                row(4, "D", null, null, 4, 4, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(observed.selected().id()).isEqualTo(4);

        var effective = selector.select(List.of(
                row(1, "A", null, null, 5, 1, "VERIFIED", false),
                row(2, "B", null, LocalDate.of(2025, 1, 2), 5, 1, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(effective.selected().id()).isEqualTo(2);

        var recorded = selector.select(List.of(
                row(1, "A", null, null, 5, 1, "VERIFIED", false),
                row(2, "B", null, null, 5, 2, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(recorded.selected().id()).isEqualTo(2);

        var id = selector.select(List.of(
                row(1, "A", null, null, 5, 2, "VERIFIED", false),
                row(2, "B", null, null, 5, 2, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(id.selected().id()).isEqualTo(2);
    }

    @Test void flagsDifferentVerifiedValuesAsConflict() {
        var result = selector.select(List.of(
                row(2, "Expired", "EXPIRED", null, 2, 2, "VERIFIED", false),
                row(1, "Granted", "GRANTED", null, 1, 1, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(2);
        assertThat(result.competing()).extracting(Observation::id).containsExactly(1L);
        assertThat(result.conflict()).isTrue();
    }

    @Test void equivalentEffectiveValuesDoNotConflict() {
        var result = selector.select(List.of(
                row(2, "GRANTED", null, null, 2, 2, "VERIFIED", false),
                row(1, "Granted", null, null, 1, 1, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(result.competing()).isEmpty();
        assertThat(result.conflict()).isFalse();
    }

    @Test void fallsBackToNewestCurrentNonRejectedValueWhenNoVerifiedRowsExist() {
        var result = selector.select(List.of(
                row(1, "Old", null, null, 1, 1, "UNVERIFIED", false),
                row(2, "New", null, null, 2, 2, "PENDING_REVIEW", false)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(2);
        assertThat(result.selected().verificationState()).isEqualTo("PENDING_REVIEW");
        assertThat(result.fallback()).isTrue();
    }

    @Test void fallbackDoesNotReplaceAQualifyingVerifiedRow() {
        var result = selector.select(List.of(
                row(2, "New unverified", null, null, 2, 2, "UNVERIFIED", false),
                row(1, "Verified", null, null, 1, 1, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(1);
        assertThat(result.fallback()).isFalse();
    }

    @Test void pendingOnlyHistoryFallsBackAtVerifiedThreshold() {
        var result = selector.select(List.of(row(1, "Review", null, null, 1, 1, "PENDING_REVIEW", false)), MinState.VERIFIED);
        assertThat(result.selected().id()).isEqualTo(1);
        assertThat(result.fallback()).isTrue();
    }

    @Test void codeAndRawValuesWithSameTextConflict() {
        var result = selector.select(List.of(
                row(2, "GRANTED", null, null, 2, 2, "VERIFIED", false),
                row(1, "Anything", "GRANTED", null, 1, 1, "VERIFIED", false)), MinState.VERIFIED);
        assertThat(result.conflict()).isTrue();
        assertThat(result.competing()).hasSize(1);
    }

    @Test void fallbackReportsConflictingValues() {
        var result = selector.select(List.of(
                row(2, "Expired", null, null, 2, 2, "PENDING_REVIEW", false),
                row(1, "Granted", null, null, 1, 1, "UNVERIFIED", false)), MinState.VERIFIED);
        assertThat(result.fallback()).isTrue();
        assertThat(result.conflict()).isTrue();
        assertThat(result.competing()).hasSize(1);
    }

    @Test void emptyHistoryReturnsNoSelectionAndNoConflict() {
        var result = selector.select(List.of(), MinState.VERIFIED);
        assertThat(result.selected()).isNull();
        assertThat(result.competing()).isEmpty();
        assertThat(result.conflict()).isFalse();
        assertThat(result.fallback()).isTrue();
    }

    private Observation row(long id, String raw, String code, LocalDate effectiveDate,
                            long observedOffset, long recordedOffset, String state, boolean superseded) {
        return new Observation(id, raw, code, effectiveDate, T0.plusSeconds(observedOffset),
                T0.plusSeconds(recordedOffset), state, superseded);
    }
}
