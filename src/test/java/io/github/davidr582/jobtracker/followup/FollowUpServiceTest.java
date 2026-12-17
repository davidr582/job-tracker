package io.github.davidr582.jobtracker.followup;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.activity.ActivityType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit-Tests für die Rechenregel "seit wann ist nichts mehr passiert?". */
class FollowUpServiceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);
    private static final Instant LONG_AGO = Instant.parse("2026-01-01T00:00:00Z");

    /** Eine Zeile der Abfrage, ohne Datenbank. */
    private record Row(Long getId, LocalDate getAppliedOn, Instant getLastStatusChange, LocalDate getLastContactOn,
                       Instant getCreatedAt) implements LastActivity {
    }

    private static Instant daysAgo(int days) {
        return TODAY.minusDays(days).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    @Test
    void lastActivity_isTheLatestOfApplicationStatusChangeAndContact() {
        Row appliedLast = new Row(1L, TODAY.minusDays(3), daysAgo(10), TODAY.minusDays(20), LONG_AGO);
        Row changedLast = new Row(2L, TODAY.minusDays(30), daysAgo(5), null, LONG_AGO);
        Row contactLast = new Row(3L, TODAY.minusDays(30), daysAgo(20), TODAY.minusDays(1), LONG_AGO);

        assertThat(FollowUpService.lastActivity(appliedLast, ZoneOffset.UTC)).isEqualTo(TODAY.minusDays(3));
        assertThat(FollowUpService.lastActivity(changedLast, ZoneOffset.UTC)).isEqualTo(TODAY.minusDays(5));
        assertThat(FollowUpService.lastActivity(contactLast, ZoneOffset.UTC)).isEqualTo(TODAY.minusDays(1));
    }

    @Test
    void lastActivity_fallsBackToCreationDate() {
        Row nothingKnown = new Row(1L, null, null, null, daysAgo(40));

        assertThat(FollowUpService.lastActivity(nothingKnown, ZoneOffset.UTC)).isEqualTo(TODAY.minusDays(40));
    }

    @Test
    void overdue_startsExactlyAtTheConfiguredNumberOfDays() {
        FollowUpRepository repository = mock(FollowUpRepository.class);
        when(repository.findLastActivities(eq(7L), any(), any())).thenReturn(List.of(
                new Row(1L, TODAY.minusDays(27), null, null, LONG_AGO),       // einen Tag zu früh
                new Row(2L, TODAY.minusDays(28), null, null, LONG_AGO),       // genau 4 Wochen
                new Row(3L, TODAY.minusDays(60), daysAgo(2), null, LONG_AGO))); // alt, aber eben bewegt

        assertThat(new FollowUpService(repository, CLOCK, 28).overdue(7L)).containsOnlyKeys(2L).containsEntry(2L, 28L);
    }

    @Test
    void overdue_asksOnlyForContactActivities_notForNotes() {
        FollowUpRepository repository = mock(FollowUpRepository.class);

        new FollowUpService(repository, CLOCK, 28).overdue(7L);

        verify(repository).findLastActivities(eq(7L), any(),
                eq(EnumSet.of(ActivityType.CALL, ActivityType.EMAIL, ActivityType.FOLLOW_UP)));
        assertThat(ActivityType.NOTE.isContact()).isFalse();
    }
}
