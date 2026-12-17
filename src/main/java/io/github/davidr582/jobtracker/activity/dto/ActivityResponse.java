package io.github.davidr582.jobtracker.activity.dto;

import io.github.davidr582.jobtracker.activity.Activity;
import io.github.davidr582.jobtracker.activity.ActivityType;
import java.time.Instant;
import java.time.LocalDate;

public record ActivityResponse(
        Long id,
        Long applicationId,
        LocalDate occurredOn,
        ActivityType type,
        String text,
        Instant createdAt
) {

    public static ActivityResponse from(Activity activity) {
        return new ActivityResponse(
                activity.getId(),
                activity.getApplication().getId(),   // lädt nichts nach, die ID kennt der Proxy
                activity.getOccurredOn(),
                activity.getType(),
                activity.getText(),
                activity.getCreatedAt());
    }
}
