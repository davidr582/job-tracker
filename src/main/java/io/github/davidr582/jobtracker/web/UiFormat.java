package io.github.davidr582.jobtracker.web;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Zeitpunkte für die Anzeige formatieren.
 *
 * <p>Die Datenbank speichert Zeitpunkte als {@link Instant} (UTC, ohne Zeitzone). Für
 * Menschen rechnen wir sie in deutsche Zeit um (Sommer-/Winterzeit inklusive). In
 * Thymeleaf: {@code ${@uiFormat.dateTime(interview.scheduledAt)}}, das {@code @}
 * spricht eine Spring-Bean an.
 */
@Component("uiFormat")
public class UiFormat {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm 'Uhr'");

    private final ZoneId zone;

    public UiFormat(@Value("${jobtracker.ui.time-zone:Europe/Berlin}") ZoneId zone) {
        this.zone = zone;
    }

    public String dateTime(Instant instant) {
        return instant == null ? "" : DATE_TIME.format(instant.atZone(zone));
    }

    /** Für {@code <input type="datetime-local">}: Ortszeit ohne Zone. */
    public LocalDateTime toLocal(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, zone);
    }

    public ZoneId zone() {
        return zone;
    }
}
