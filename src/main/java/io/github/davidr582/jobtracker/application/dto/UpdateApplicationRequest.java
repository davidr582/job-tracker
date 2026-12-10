package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.hibernate.validator.constraints.URL;

/**
 * Daten für das vollständige Ersetzen einer Bewerbung (PUT).
 *
 * <p>PUT bedeutet "ersetze die Ressource komplett". Deshalb ist hier auch der
 * Status Pflicht. Felder, die fehlen, werden auf null gesetzt.
 */
public record UpdateApplicationRequest(
        @NotBlank @Size(max = 255) String position,
        @NotBlank @Size(max = 255) String company,
        @NotNull ApplicationStatus status,
        @URL @Size(max = 2048) String jobUrl,
        @PastOrPresent LocalDate appliedOn,
        @Size(max = 5000) String notes
) {
}
