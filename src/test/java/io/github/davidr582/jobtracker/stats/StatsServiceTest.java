package io.github.davidr582.jobtracker.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse.WeekStats;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StatsServiceTest {

    /** Donnerstag, 10.12.2026. Der Montag dieser Woche ist der 07.12. */
    private static final Clock THURSDAY = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);
    private static final long OWNER = 7L;

    /*
     * Testdaten für die Projektions-Interfaces: Ein Record mit Komponenten namens
     * "getWeekStart" erzeugt genau die Methode getWeekStart() und erfüllt so das Interface.
     */
    record Week(LocalDate getWeekStart, long getCount) implements StatsRepository.WeekCount {
    }

    record Source(String getSource, long getApplications, long getResponses, long getInterviews, long getOffers)
            implements StatsRepository.SourceSuccess {
    }

    record Time(Double getAverageDays, long getSamples) implements StatsRepository.ResponseTime {
    }

    private StatsRepository repository;
    private StatsService service;

    @BeforeEach
    void setUp() {
        repository = mock(StatsRepository.class);
        service = new StatsService(repository, THURSDAY);
        when(repository.countByStatus(OWNER)).thenReturn(List.of());
        when(repository.countPerWeek(eq(OWNER), any())).thenReturn(List.of());
        when(repository.successBySource(eq(OWNER), anyCollection(), anyCollection(), anyCollection()))
                .thenReturn(List.of());
        when(repository.responseTime(eq(OWNER), anyCollection())).thenReturn(new Time(null, 0));
    }

    @Test
    void withoutData_everyStatusIsZero_andRatesAreNull() {
        StatsResponse stats = service.stats(OWNER, 4);

        assertThat(stats.totalApplications()).isZero();
        assertThat(stats.byStatus()).hasSize(ApplicationStatus.values().length).containsValue(0L).doesNotContainValue(1L);
        // "keine Daten" ist nicht dasselbe wie "0 % Erfolg"
        assertThat(stats.responseRate()).isNull();
        assertThat(stats.averageDaysToFirstResponse()).isNull();
    }

    @Test
    void perWeek_fillsMissingWeeksWithZero_endingWithCurrentWeek() {
        when(repository.countPerWeek(OWNER, LocalDate.of(2026, 11, 16)))
                .thenReturn(List.of(new Week(LocalDate.of(2026, 11, 23), 3)));

        StatsResponse stats = service.stats(OWNER, 4);

        assertThat(stats.applicationsPerWeek()).containsExactly(
                new WeekStats(LocalDate.of(2026, 11, 16), 0),
                new WeekStats(LocalDate.of(2026, 11, 23), 3),
                new WeekStats(LocalDate.of(2026, 11, 30), 0),
                new WeekStats(LocalDate.of(2026, 12, 7), 0));
    }

    @Test
    void totalsAndRates_areSummedOverSources_andRounded() {
        when(repository.countByStatus(OWNER)).thenReturn(List.of(
                new StatusCount(ApplicationStatus.APPLIED, 5), new StatusCount(ApplicationStatus.WISHLIST, 2)));
        when(repository.successBySource(eq(OWNER), anyCollection(), anyCollection(), anyCollection()))
                .thenReturn(List.of(
                        new Source("LINKEDIN", 3, 1, 1, 0),
                        new Source(null, 3, 1, 0, 0)));
        when(repository.responseTime(eq(OWNER), anyCollection())).thenReturn(new Time(6.6666667, 3));

        StatsResponse stats = service.stats(OWNER, 1);

        assertThat(stats.totalApplications()).isEqualTo(7);
        assertThat(stats.byStatus()).containsEntry(ApplicationStatus.APPLIED, 5L);
        assertThat(stats.sentApplications()).isEqualTo(6);
        assertThat(stats.respondedApplications()).isEqualTo(2);
        assertThat(stats.responseRate()).isEqualTo(0.33);              // 2 / 6
        assertThat(stats.averageDaysToFirstResponse()).isEqualTo(6.7);
        assertThat(stats.bySource().getFirst().source()).isEqualTo(ApplicationSource.LINKEDIN);
        assertThat(stats.bySource().getFirst().responseRate()).isEqualTo(0.33);
        assertThat(stats.bySource().get(1).source()).isNull();
    }

    @Test
    void rounding_isHalfUp() {
        assertThat(StatsService.rate(1, 8)).isEqualTo(0.13);   // 0.125 → 0.13
        assertThat(StatsService.rate(0, 0)).isNull();
        assertThat(StatsService.round(2.25, 1)).isEqualTo(2.3);
    }
}
