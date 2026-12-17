package io.github.davidr582.jobtracker.activity.dto;

import io.github.davidr582.jobtracker.activity.ActivityType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * Daten für eine neue Aktivität, z. B.
 * {@code {"occurredOn": "2026-12-15", "type": "CALL", "text": "Recruiterin meldet sich nächste Woche"}}.
 *
 * @param occurredOn wann es passiert ist; nicht in der Zukunft (dafür gibt es Interviews)
 */
public record ActivityRequest(
        @NotNull @PastOrPresent LocalDate occurredOn,
        @NotNull ActivityType type,
        @NotBlank @Size(max = 2000) String text
) {
}
