package com.ipguard.domain.patent;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Pure selection logic for choosing the current patent status; it has no Spring or database dependencies. */
public final class CurrentObservationSelector {
    public enum MinState { VERIFIED, UNVERIFIED }

    public record Observation(long id, String rawStatus, String standardStatusCode,
                              LocalDate statusEffectiveDate, Instant observedAt, Instant recordedAt,
                              String verificationState, boolean superseded) { }

    public record Selection(Observation selected, List<Observation> competing,
                            boolean conflict, boolean fallback) { }

    private static final Comparator<Observation> NEWEST_FIRST =
            Comparator.comparing(Observation::observedAt, Comparator.reverseOrder())
                    .thenComparing(Observation::statusEffectiveDate,
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(Observation::recordedAt, Comparator.reverseOrder())
                    .thenComparing(Observation::id, Comparator.reverseOrder());

    public Selection select(Collection<Observation> history, MinState minState) {
        List<Observation> current = history.stream()
                .filter(observation -> !observation.superseded())
                .filter(observation -> !"REJECTED".equals(observation.verificationState()))
                .sorted(NEWEST_FIRST)
                .toList();

        List<Observation> qualifying = current.stream()
                .filter(observation -> minState == MinState.UNVERIFIED
                        || "VERIFIED".equals(observation.verificationState()))
                .toList();
        boolean fallback = qualifying.isEmpty();
        List<Observation> selectionPool = fallback ? current : qualifying;
        Observation selected = selectionPool.isEmpty() ? null : selectionPool.getFirst();
        if (selected == null) return new Selection(null, List.of(), false, fallback);

        StatusValue selectedValue = effectiveValue(selected);
        List<Observation> competing = new ArrayList<>();
        for (Observation observation : selectionPool) {
            if (observation.id() != selected.id() && !effectiveValue(observation).equals(selectedValue)) {
                competing.add(observation);
            }
        }
        return new Selection(selected, List.copyOf(competing), !competing.isEmpty(), fallback);
    }

    private StatusValue effectiveValue(Observation observation) {
        if (observation.standardStatusCode() != null) {
            return new StatusValue(true, observation.standardStatusCode());
        }
        return new StatusValue(false, observation.rawStatus().trim().toUpperCase(Locale.ROOT));
    }

    private record StatusValue(boolean canonicalCode, String value) { }
}
