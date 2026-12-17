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
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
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

    /**
     * Zwei Anfragen haben DENSELBEN Datensatz fast gleichzeitig geändert: Beide
     * haben Version 3 gelesen, die erste schreibt Version 4, beim UPDATE der zweiten
     * passt "WHERE version = 3" nicht mehr. Hibernate wirft dann diese Exception.
     * Für den Client ist das derselbe Fall wie {@link VersionConflictException}.
     */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ProblemDetail handleOptimisticLock(ObjectOptimisticLockingFailureException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "Der Datensatz wurde gerade gleichzeitig geändert. Bitte neu laden.");
        problem.setTitle("Zwischenzeitlich geändert");
        return problem;
    }

    @ExceptionHandler(BadRequestException.class)
    public ProblemDetail handleBadRequest(BadRequestException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Ungültige Eingabe");
        return problem;
    }

    /**
     * 401 Unauthorized: kein, ein abgelaufenes oder ein gefälschtes Token, oder ein
     * falsches Passwort beim Login. Der Header {@code WWW-Authenticate: Bearer} sagt
     * dem Client laut HTTP-Standard, WIE er sich anmelden soll.
     *
     * <p>Bei falschen Zugangsdaten zeigen wir die Meldung (die ist bewusst allgemein
     * gehalten). Bei Token-Fehlern nicht: Details wie "Signatur ungültig" helfen nur
     * einem Angreifer beim Ausprobieren.
     */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex) {
        String detail = ex instanceof BadCredentialsException
                ? ex.getMessage()
                : "Für diese Anfrage ist ein gültiges Token nötig.";
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, detail);
        problem.setTitle("Nicht angemeldet");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(problem);
    }

    /**
     * 429 Too Many Requests, z. B. Login nach zu vielen Fehlversuchen gesperrt.
     * {@code Retry-After} nennt die Sekunden bis zum nächsten erlaubten Versuch
     * (aufgerundet, damit ein Client nicht eine Sekunde zu früh wieder anklopft).
     */
    @ExceptionHandler(TooManyRequestsException.class)
    public ResponseEntity<ProblemDetail> handleTooManyRequests(TooManyRequestsException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage());
        problem.setTitle("Zu viele Versuche");
        long seconds = Math.max(1, ex.retryAfter().toSeconds() + (ex.retryAfter().toNanosPart() > 0 ? 1 : 0));
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, Long.toString(seconds))
                .body(problem);
    }

    /** 403 Forbidden: angemeldet, aber ohne die nötige Rolle (z. B. kein ADMIN). */
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.FORBIDDEN, "Dafür fehlt dir die Berechtigung.");
        problem.setTitle("Zugriff verweigert");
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
