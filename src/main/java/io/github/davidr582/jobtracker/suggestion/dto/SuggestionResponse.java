package io.github.davidr582.jobtracker.suggestion.dto;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.suggestion.MailSuggestion;
import io.github.davidr582.jobtracker.suggestion.SuggestionState;
import java.time.Instant;

/** Antwort der API: genug, damit der Agent sieht, was aus seinem Vorschlag geworden ist. */
public record SuggestionResponse(
        Long id,
        String externalId,
        SuggestionState state,
        String companyName,
        String position,
        ApplicationStatus status,
        Long applicationId,
        Instant createdAt
) {

    public static SuggestionResponse from(MailSuggestion s) {
        return new SuggestionResponse(s.getId(), s.getExternalId(), s.getState(), s.getCompanyName(),
                s.getPosition(), s.getStatus(), s.getApplicationId(), s.getCreatedAt());
    }
}
