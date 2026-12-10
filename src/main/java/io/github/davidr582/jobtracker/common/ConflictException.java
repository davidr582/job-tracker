package io.github.davidr582.jobtracker.common;

import java.io.Serial;
import java.util.Map;

/**
 * Die Anfrage ist an sich gültig, passt aber nicht zum aktuellen Zustand der Daten,
 * z. B. "Firmenname existiert schon". Der {@link GlobalExceptionHandler} macht
 * daraus HTTP 409 Conflict.
 */
public class ConflictException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public ConflictException(String message) {
        super(message);
    }

    /** Überschrift der Fehlerantwort. Unterklassen können sie anpassen. */
    public String title() {
        return "Konflikt";
    }

    /**
     * Zusätzliche Felder für die Fehlerantwort. Unterklassen können hier mehr
     * liefern, ohne dass der {@link GlobalExceptionHandler} sie kennen muss.
     */
    public Map<String, Object> details() {
        return Map.of();
    }
}
