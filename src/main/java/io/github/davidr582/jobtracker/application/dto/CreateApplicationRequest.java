package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import org.hibernate.validator.constraints.URL;

/**
 * Daten, die ein Client zum Anlegen einer Bewerbung schickt (POST).
 *
 * <p>Die Annotationen sind Validierungsregeln. Sie werden geprüft, sobald im
 * Controller {@code @Valid} davor steht. Bei Verstößen antwortet die API mit 400.
 *
 * @param status optional, Standard ist {@link ApplicationStatus#WISHLIST}
 */
public record CreateApplicationRequest(
        @NotBlank @Size(max = 255) String position,
        @NotBlank @Size(max = 255) String company,
        ApplicationStatus status,
        @URL @Size(max = 2048) String jobUrl,
        @PastOrPresent LocalDate appliedOn,
        @Size(max = 5000) String notes
) {
}
