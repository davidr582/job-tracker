package io.github.davidr582.jobtracker.interview.dto;

import io.github.davidr582.jobtracker.interview.Interview;
import io.github.davidr582.jobtracker.interview.InterviewType;
import java.time.Instant;

public record InterviewResponse(
        Long id,
        Long applicationId,
        Instant scheduledAt,
        InterviewType type,
        String location,
        String notes,
        Instant createdAt,
        Instant updatedAt,
        Long version
) {

    public static InterviewResponse from(Interview interview) {
        return new InterviewResponse(
                interview.getId(),
                // getId() auf einem LAZY-Proxy lädt nichts nach: Die ID kennt der Proxy schon.
                interview.getApplication().getId(),
                interview.getScheduledAt(),
                interview.getType(),
                interview.getLocation(),
                interview.getNotes(),
                interview.getCreatedAt(),
                interview.getUpdatedAt(),
                interview.getVersion());
    }
}
