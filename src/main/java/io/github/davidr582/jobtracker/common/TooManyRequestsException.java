package io.github.davidr582.jobtracker.common;

import java.io.Serial;
import java.time.Duration;

/**
 * Zu viele Anfragen in kurzer Zeit, z. B. zu viele falsche Passwörter. Wird zu
 * HTTP 429 mit dem Header {@code Retry-After} (Sekunden bis zum nächsten Versuch).
 */
public class TooManyRequestsException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Duration retryAfter;

    public TooManyRequestsException(String message, Duration retryAfter) {
        super(message);
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
