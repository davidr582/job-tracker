package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.common.ConflictException;
import java.io.Serial;
import java.util.Map;

/**
 * Ein verbotener Statuswechsel, z. B. von REJECTED zurück zu APPLIED.
 * Wird zu HTTP 409 Conflict. Die Antwort nennt auch die erlaubten Ziele, damit
 * ein Client (z. B. ein Frontend) sinnvolle Optionen anbieten kann.
 */
public class InvalidStatusTransitionException extends ConflictException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final ApplicationStatus from;
    private final ApplicationStatus to;

    public InvalidStatusTransitionException(ApplicationStatus from, ApplicationStatus to) {
        super("Statuswechsel von %s nach %s ist nicht erlaubt".formatted(from, to));
        this.from = from;
        this.to = to;
    }

    @Override
    public String title() {
        return "Statuswechsel nicht erlaubt";
    }

    @Override
    public Map<String, Object> details() {
        return Map.of(
                "currentStatus", from,
                "requestedStatus", to,
                "allowedStatuses", from.allowedNextStatuses());
    }
}
