package io.github.davidr582.jobtracker.application;

import static io.github.davidr582.jobtracker.application.ApplicationStatus.ACCEPTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.APPLIED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.INTERVIEW;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.OFFER;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.REJECTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.SCREENING;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WISHLIST;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WITHDRAWN;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Unit-Tests für die Statusregeln. Kein Spring, keine Datenbank: reines Java.
 */
class ApplicationStatusTest {

    /**
     * Die erwarteten Regeln, BEWUSST noch einmal unabhängig vom Produktivcode
     * aufgeschrieben. Würden wir hier allowedNextStatuses() aufrufen, würde der Test
     * den Code mit sich selbst vergleichen und könnte nie fehlschlagen.
     */
    private static final Map<ApplicationStatus, Set<ApplicationStatus>> EXPECTED = Map.of(
            WISHLIST, Set.of(APPLIED, WITHDRAWN),
            APPLIED, Set.of(SCREENING, INTERVIEW, OFFER, REJECTED, WITHDRAWN),
            SCREENING, Set.of(INTERVIEW, OFFER, REJECTED, WITHDRAWN),
            INTERVIEW, Set.of(OFFER, REJECTED, WITHDRAWN),
            OFFER, Set.of(ACCEPTED, REJECTED, WITHDRAWN),
            ACCEPTED, Set.of(),
            REJECTED, Set.of(),
            WITHDRAWN, Set.of());

    /** Alle 8 × 8 = 64 Kombinationen aus Start- und Zielstatus, jeweils mit der erwarteten Antwort. */
    static Stream<Arguments> allCombinations() {
        return Arrays.stream(ApplicationStatus.values())
                .flatMap(from -> Arrays.stream(ApplicationStatus.values())
                        .map(to -> Arguments.of(from, to, EXPECTED.get(from).contains(to))));
    }

    /*
     * @ParameterizedTest: EIN Test, der mit vielen Eingaben läuft. Jede Kombination
     * erscheint im Testbericht als eigener Fall, z. B. "APPLIED → WISHLIST: erlaubt = false".
     */
    @ParameterizedTest(name = "{0} → {1}: erlaubt = {2}")
    @MethodSource("allCombinations")
    void canTransitionTo_followsTheRules(ApplicationStatus from, ApplicationStatus to, boolean expected) {
        assertThat(from.canTransitionTo(to)).isEqualTo(expected);
    }

    @Test
    void expectedRules_coverEveryStatus() {
        // Schutz für diesen Test selbst: Kommt ein Status dazu, muss er oben eingetragen werden.
        assertThat(EXPECTED).containsOnlyKeys(ApplicationStatus.values());
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStatus.class, names = {"ACCEPTED", "REJECTED", "WITHDRAWN"})
    void finalStatuses_areFinal(ApplicationStatus status) {
        assertThat(status.isFinal()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = ApplicationStatus.class, names = {"ACCEPTED", "REJECTED", "WITHDRAWN"},
            mode = EnumSource.Mode.EXCLUDE)
    void activeStatuses_areNotFinal(ApplicationStatus status) {
        assertThat(status.isFinal()).isFalse();
    }

    @ParameterizedTest
    @EnumSource(ApplicationStatus.class)
    void noStatus_canTransitionToItself(ApplicationStatus status) {
        assertThat(status.canTransitionTo(status)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(ApplicationStatus.class)
    void nothing_leadsBackToWishlist(ApplicationStatus status) {
        assertThat(status.canTransitionTo(WISHLIST)).isFalse();
    }
}
