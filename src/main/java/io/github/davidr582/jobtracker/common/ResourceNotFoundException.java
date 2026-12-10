package io.github.davidr582.jobtracker.common;

/**
 * Wird geworfen, wenn eine angefragte Ressource nicht existiert.
 * Der {@link GlobalExceptionHandler} macht daraus HTTP 404.
 *
 * <p>Eine RuntimeException ("unchecked"), damit nicht jede Methode
 * "throws ResourceNotFoundException" deklarieren muss.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String resourceName, Object id) {
        super("%s mit ID %s wurde nicht gefunden".formatted(resourceName, id));
    }
}
