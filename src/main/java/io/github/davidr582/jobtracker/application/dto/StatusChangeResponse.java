package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.StatusChange;
import java.time.Instant;

/** Ein Eintrag der Statushistorie, z. B. {"from": "APPLIED", "to": "INTERVIEW", "changedAt": "..."}. */
public record StatusChangeResponse(ApplicationStatus from, ApplicationStatus to, Instant changedAt) {

    public static StatusChangeResponse from(StatusChange change) {
        return new StatusChangeResponse(change.getFromStatus(), change.getToStatus(), change.getChangedAt());
    }
}
