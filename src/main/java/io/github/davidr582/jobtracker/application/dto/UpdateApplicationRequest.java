package io.github.davidr582.jobtracker.application.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.hibernate.validator.constraints.URL;

/**
 * Daten für das vollständige Ersetzen einer Bewerbung (PUT).
 *
 * <p>Der Status fehlt hier absichtlich: Er unterliegt Regeln und wird nur über
 * {@code PATCH /api/applications/{id}/status} geändert.
 */
public record UpdateApplicationRequest(
        @NotBlank @Size(max = 255) String position,
        @NotNull Long companyId,
        @URL @Size(max = 2048) String jobUrl,
        @PastOrPresent LocalDate appliedOn,
        @Size(max = 5000) String notes
) {
}
