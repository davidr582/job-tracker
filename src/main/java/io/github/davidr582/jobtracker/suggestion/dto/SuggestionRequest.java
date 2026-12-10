package io.github.davidr582.jobtracker.suggestion.dto;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.interview.InterviewType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Was ein Agent über eine Mail weiß. Pflicht sind nur Mail-ID, Firma und Status,
 * alles andere hilft beim Übernehmen.
 *
 * <p>Die Links müssen mit http(s) beginnen: Sie landen später als Link auf der Seite,
 * und ein {@code javascript:}-Link wäre dort ein Einfallstor für Schadcode.
 */
public record SuggestionRequest(
        @Schema(description = "Eindeutige ID der Mail im Postfach, z. B. die Gmail-Message-ID",
                example = "18c2f0a9b4e5d6c7")
        @NotBlank @Size(max = 200) String externalId,
        @Schema(description = "Wann die Mail ankam, mit Zeitzone", example = "2026-12-09T14:30:00+01:00")
        OffsetDateTime receivedAt,
        @Schema(example = "Ihre Bewerbung als Java Developer") @Size(max = 300) String subject,
        @Schema(description = "Link zur Mail, nur http(s)", example = "https://mail.google.com/mail/u/0/#all/18c2f0a9b4e5d6c7")
        @Size(max = 2048) @Pattern(regexp = "https?://.+", message = "muss mit http:// oder https:// beginnen")
        String mailUrl,
        @Schema(example = "Nordlicht Software GmbH") @NotBlank @Size(max = 255) String companyName,
        @Schema(example = "Junior Java Developer") @Size(max = 255) String position,
        @Schema(description = "Der Status, den die Mail nahelegt, z. B. REJECTED bei einer Absage")
        @NotNull ApplicationStatus status,
        @Schema(description = "Datum der Bewerbung, falls aus der Mail erkennbar") LocalDate appliedOn,
        @Schema(description = "Termin, falls die Mail zu einem Gespräch einlädt", example = "2026-12-15T10:00:00+01:00")
        OffsetDateTime interviewAt,
        InterviewType interviewType,
        ApplicationSource source,
        @Size(max = 2048) @Pattern(regexp = "https?://.+", message = "muss mit http:// oder https:// beginnen")
        String jobUrl,
        @Schema(description = "Kurze Zusammenfassung in eigenen Worten, keine ganze Mail")
        @Size(max = 2000) String summary
) {
}
