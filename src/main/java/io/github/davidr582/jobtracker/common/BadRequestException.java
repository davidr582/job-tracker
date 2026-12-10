package io.github.davidr582.jobtracker.common;

import java.io.Serial;

/**
 * 400 Bad Request für Eingabefehler, die Bean Validation (@NotBlank, @Size ...)
 * nicht abdecken kann, z. B. ein Passwort, das in Bytes gemessen zu lang ist.
 */
public class BadRequestException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public BadRequestException(String message) {
        super(message);
    }
}
