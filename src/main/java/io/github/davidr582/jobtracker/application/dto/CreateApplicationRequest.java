package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.hibernate.validator.constraints.URL;

/**
 * Daten, die ein Client zum Anlegen einer Bewerbung schickt (POST).
 *
 * @param companyId ID einer existierenden Firma (vorher über /api/companies anlegen)
 * @param status    optional, Standard ist {@link ApplicationStatus#WISHLIST}. Beim
 *                  Anlegen ist jeder Status erlaubt, damit man auch Bewerbungen
 *                  nachtragen kann, die schon weiter fortgeschritten sind.
 */
public record CreateApplicationRequest(
        @NotBlank @Size(max = 255) String position,
        @NotNull Long companyId,
        ApplicationStatus status,
        @URL @Size(max = 2048) String jobUrl,
        @PastOrPresent LocalDate appliedOn,
        @Size(max = 5000) String notes
) {
}
