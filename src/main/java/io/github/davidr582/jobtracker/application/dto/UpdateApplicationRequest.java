package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Set;
import org.hibernate.validator.constraints.URL;

/**
 * Daten für das vollständige Ersetzen einer Bewerbung (PUT).
 *
 * <p>Der Status fehlt hier absichtlich: Er unterliegt Regeln und wird nur über
 * {@code PATCH /api/applications/{id}/status} geändert.
 *
 * @param version die Version, die der Client zuletzt gelesen hat (Optimistic Locking).
 *                Weicht sie ab: 409. Fehlt sie: keine Prüfung.
 */
public record UpdateApplicationRequest(
        @NotBlank @Size(max = 255) String position,
        @NotNull Long companyId,
        ApplicationSource source,
        @URL @Size(max = 2048) String jobUrl,
        @PastOrPresent LocalDate appliedOn,
        @Size(max = 5000) String notes,
        @Size(max = 20) Set<@NotBlank @Size(max = 50) String> tags,
        Long version
) {
}
