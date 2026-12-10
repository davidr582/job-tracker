package io.github.davidr582.jobtracker.common;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Zentrale Fehlerbehandlung für alle Controller.
 *
 * <p>Jeder Fehler wird als "Problem Details"-JSON nach RFC 9457 beantwortet, z. B.:
 * <pre>
 * {
 *   "type": "about:blank",
 *   "title": "Ressource nicht gefunden",
 *   "status": 404,
 *   "detail": "Bewerbung mit ID 42 wurde nicht gefunden",
 *   "instance": "/api/applications/42"
 * }
 * </pre>
 *
 * <p>Die Basisklasse {@link ResponseEntityExceptionHandler} behandelt bereits alle
 * Standardfehler von Spring MVC (kaputtes JSON, falsche HTTP-Methode, "abc" statt
 * Zahl in der URL ...) im selben Format. Wir ergänzen nur unsere eigenen Fälle.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Ein einzelner Validierungsfehler, z. B. {"field": "position", "message": "darf nicht leer sein"}. */
    public record FieldViolation(String field, String message) {
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
        problem.setTitle("Ressource nicht gefunden");
        return problem;
    }

    /**
     * 409 Conflict: Die Anfrage passt nicht zum aktuellen Zustand der Daten.
     * Unterklassen (z. B. verbotener Statuswechsel) liefern über details()
     * zusätzliche Felder, die wir einfach mit in die Antwort schreiben.
     */
    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, ex.getMessage());
        problem.setTitle(ex.title());
        ex.details().forEach(problem::setProperty);
        return problem;
    }

    /** z. B. {@code ?sort=gibtsNicht}: Sortieren nach einem unbekannten Feld → 400 statt 500. */
    @ExceptionHandler(PropertyReferenceException.class)
    public ProblemDetail handleUnknownProperty(PropertyReferenceException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Unbekanntes Feld: '%s'".formatted(ex.getPropertyName()));
        problem.setTitle("Ungültige Anfrage");
        return problem;
    }

    /**
     * Verstöße gegen @NotBlank, @PastOrPresent usw. Spring liefert hier schon 400.
     * Wir ergänzen eine Liste, WELCHE Felder falsch sind. Ein Frontend kann die
     * Meldungen dann direkt neben den Eingabefeldern anzeigen.
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        List<FieldViolation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldViolation(error.getField(), error.getDefaultMessage()))
                .toList();

        ProblemDetail problem = ex.getBody();
        problem.setTitle("Ungültige Eingabe");
        problem.setDetail("Die Anfrage enthält %d ungültige(s) Feld(er).".formatted(violations.size()));
        problem.setProperty("errors", violations);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /**
     * Auffangnetz für alles Unerwartete (Programmierfehler). Der Client bekommt
     * eine neutrale Meldung, die Details (Stacktrace) landen nur im Log. So geben
     * wir keine Interna preis, die einem Angreifer helfen könnten.
     */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unerwarteter Fehler", ex);
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "Ein unerwarteter Fehler ist aufgetreten.");
        problem.setTitle("Interner Serverfehler");
        return problem;
    }
}
