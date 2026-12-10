package io.github.davidr582.jobtracker.stats.dto;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Antwort von {@code GET /api/stats}.
 *
 * <p>Quoten sind Werte zwischen 0 und 1 (0.25 = 25 %), auf zwei Stellen gerundet.
 * Sie sind {@code null}, wenn es nichts zu teilen gibt (0 abgeschickte Bewerbungen):
 * "keine Daten" ist etwas anderes als "0 % Erfolg".
 *
 * @param totalApplications          alle Bewerbungen, auch Merkliste
 * @param byStatus                   Anzahl pro Status, alle Status, auch mit 0
 * @param sentApplications           abgeschickte Bewerbungen
 * @param respondedApplications      davon mit Rückmeldung (auch Absagen)
 * @param responseRate               respondedApplications / sentApplications
 * @param averageDaysToFirstResponse Tage bis zur ersten Rückmeldung, eine Nachkommastelle
 * @param applicationsPerWeek        abgeschickte Bewerbungen pro Woche (Montag), lückenlos, älteste zuerst
 * @param bySource                   Erfolg nach Quelle, größte Quelle zuerst
 */
public record StatsResponse(
        long totalApplications,
        Map<ApplicationStatus, Long> byStatus,
        long sentApplications,
        long respondedApplications,
        Double responseRate,
        Double averageDaysToFirstResponse,
        List<WeekStats> applicationsPerWeek,
        List<SourceStats> bySource
) {

    public record WeekStats(LocalDate weekStart, long count) {
    }

    /**
     * @param source       null = Quelle nicht angegeben
     * @param interviews   mindestens bis zur Interview-Phase gekommen
     * @param offers       ein Angebot bekommen
     * @param responseRate responses / applications
     */
    public record SourceStats(ApplicationSource source, long applications, long responses, long interviews,
                              long offers, Double responseRate) {
    }
}
