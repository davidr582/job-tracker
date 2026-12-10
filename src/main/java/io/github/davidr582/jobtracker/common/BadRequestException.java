package io.github.davidr582.jobtracker.common;

/**
 * 400 Bad Request für Eingabefehler, die Bean Validation (@NotBlank, @Size ...)
 * nicht abdecken kann, z. B. ein Passwort, das in Bytes gemessen zu lang ist.
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
