package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Set;
import org.hibernate.validator.constraints.URL;

/**
 * Daten, die ein Client zum Anlegen einer Bewerbung schickt (POST).
 *
 * @param companyId ID einer existierenden Firma (vorher über /api/companies anlegen)
 * @param status    optional, Standard ist {@link ApplicationStatus#WISHLIST}. Beim
 *                  Anlegen ist jeder Status erlaubt, damit man auch Bewerbungen
 *                  nachtragen kann, die schon weiter fortgeschritten sind.
 * @param source    optional: woher kam die Stelle?
 * @param tags      optional, höchstens 20. {@code Set<@NotBlank ...>}: Die Regeln
 *                  gelten für JEDES einzelne Tag (\"Container Element Constraints\").
 */
public record CreateApplicationRequest(
        @NotBlank @Size(max = 255) String position,
        @NotNull Long companyId,
        ApplicationStatus status,
        ApplicationSource source,
        @URL @Size(max = 2048) String jobUrl,
        @PastOrPresent LocalDate appliedOn,
        @Size(max = 5000) String notes,
        @Size(max = 20) Set<@NotBlank @Size(max = 50) String> tags
) {
}
