package io.github.davidr582.jobtracker.stats;

import static io.github.davidr582.jobtracker.application.ApplicationStatus.ACCEPTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.INTERVIEW;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.OFFER;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.REJECTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.SCREENING;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse.SourceStats;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse.WeekStats;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Setzt die Statistik aus mehreren Abfragen zusammen.
 *
 * <p>{@code @Transactional(readOnly = true)}: Alle Abfragen laufen in EINER
 * Transaktion und sehen damit denselben Datenstand. Ohne Transaktion könnte sich
 * zwischen zwei Abfragen etwas ändern, und die Zahlen würden nicht zusammenpassen.
 */
@Service
@Transactional(readOnly = true)
public class StatsService {

    /** Die Firma hat geantwortet, auch eine Absage ist eine Antwort. Ein eigener Rückzug nicht. */
    static final Set<ApplicationStatus> RESPONSE_STATUSES = Set.of(SCREENING, INTERVIEW, OFFER, ACCEPTED, REJECTED);
    /** Mindestens bis zur Interview-Phase gekommen. */
    static final Set<ApplicationStatus> INTERVIEW_STATUSES = Set.of(INTERVIEW, OFFER, ACCEPTED);
    static final Set<ApplicationStatus> OFFER_STATUSES = Set.of(OFFER, ACCEPTED);

    private final StatsRepository repository;
    private final Clock clock;

    public StatsService(StatsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** @param weeks wie viele Wochen (einschließlich der aktuellen) die Wochenübersicht zeigt */
    public StatsResponse stats(Long ownerId, int weeks) {
        Map<ApplicationStatus, Long> byStatus = countByStatus(ownerId);
        long total = byStatus.values().stream().mapToLong(Long::longValue).sum();

        List<SourceStats> bySource = repository.successBySource(ownerId,
                        names(RESPONSE_STATUSES), names(INTERVIEW_STATUSES), names(OFFER_STATUSES)).stream()
                .map(row -> new SourceStats(
                        row.getSource() == null ? null : ApplicationSource.valueOf(row.getSource()),
                        row.getApplications(), row.getResponses(), row.getInterviews(), row.getOffers(),
                        rate(row.getResponses(), row.getApplications())))
                .toList();
        // Die Gesamtzahlen sind die Summe über alle Quellen, also keine weitere Abfrage nötig
        long sent = bySource.stream().mapToLong(SourceStats::applications).sum();
        long responded = bySource.stream().mapToLong(SourceStats::responses).sum();

        StatsRepository.ResponseTime responseTime = repository.responseTime(ownerId, names(RESPONSE_STATUSES));

        return new StatsResponse(total, byStatus, sent, responded, rate(responded, sent),
                round(responseTime.getAverageDays(), 1), perWeek(ownerId, weeks), bySource);
    }

    /** Alle Status in fester Reihenfolge, auch die mit 0. Ein Diagramm braucht keine Lücken. */
    private Map<ApplicationStatus, Long> countByStatus(Long ownerId) {
        Map<ApplicationStatus, Long> result = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            result.put(status, 0L);
        }
        repository.countByStatus(ownerId).forEach(row -> result.put(row.status(), row.count()));
        return result;
    }

    /**
     * Die Datenbank liefert nur Wochen MIT Bewerbungen. Hier entsteht daraus eine
     * lückenlose Liste der letzten {@code weeks} Wochen, fehlende mit 0.
     */
    private List<WeekStats> perWeek(Long ownerId, int weeks) {
        LocalDate thisMonday = LocalDate.now(clock).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate firstMonday = thisMonday.minusWeeks(weeks - 1L);

        Map<LocalDate, Long> counts = repository.countPerWeek(ownerId, firstMonday).stream()
                .collect(Collectors.toMap(StatsRepository.WeekCount::getWeekStart, StatsRepository.WeekCount::getCount));

        List<WeekStats> result = new ArrayList<>(weeks);
        for (LocalDate monday = firstMonday; !monday.isAfter(thisMonday); monday = monday.plusWeeks(1)) {
            result.add(new WeekStats(monday, counts.getOrDefault(monday, 0L)));
        }
        return result;
    }

    private static List<String> names(Set<ApplicationStatus> statuses) {
        return statuses.stream().map(Enum::name).sorted().toList();
    }

    /** part / total auf zwei Stellen, null wenn total 0 ist (statt durch 0 zu teilen). */
    static Double rate(long part, long total) {
        return total == 0 ? null : round((double) part / total, 2);
    }

    /**
     * Rundet kaufmännisch. BigDecimal statt Math.round(x * 100) / 100.0, denn bei
     * double kann z. B. 0.125 intern als 0.12499999... gespeichert sein.
     */
    static Double round(Double value, int digits) {
        return value == null ? null : BigDecimal.valueOf(value).setScale(digits, RoundingMode.HALF_UP).doubleValue();
    }
}
