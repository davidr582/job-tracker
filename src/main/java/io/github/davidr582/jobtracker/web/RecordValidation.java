package io.github.davidr582.jobtracker.web;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;

/**
 * Prüft einen API-Request-Record (z. B. {@code CreateApplicationRequest}) und trägt die
 * Fehler in das {@link BindingResult} des Formulars ein.
 *
 * <p><b>Warum?</b> Die Regeln ({@code @NotBlank}, {@code @Size}, {@code @URL} ...) stehen
 * schon an den Records der API. Würden wir sie im Formular nochmal hinschreiben, könnte
 * jemand eine Regel an einer Stelle ändern und an der anderen vergessen. So gibt es sie
 * nur einmal. Voraussetzung: Die Formularfelder heißen wie die Record-Felder.
 */
@Component
public class RecordValidation {

    private final Validator validator;

    public RecordValidation(Validator validator) {
        this.validator = validator;
    }

    /**
     * @param ignoredFields Felder, deren Fehler hier keine Rolle spielen (z. B. companyId,
     *                      wenn stattdessen eine neue Firma angelegt werden soll)
     */
    public void validate(Object request, BindingResult result, String... ignoredFields) {
        Set<String> ignored = Set.of(ignoredFields);
        for (ConstraintViolation<Object> violation : validator.validate(request)) {
            // "tags[].<element>" -> "tags": der Fehler gehört zum ganzen Feld im Formular
            String field = violation.getPropertyPath().iterator().next().getName();
            if (ignored.contains(field) || result.hasFieldErrors(field)) {
                continue;   // ein Fehler pro Feld reicht
            }
            // getRawFieldValue: der Wert, wie ihn der Nutzer eingegeben hat, damit das
            // Formular ihn wieder anzeigt
            result.addError(new FieldError(result.getObjectName(), field,
                    result.getRawFieldValue(field), false, null, null, violation.getMessage()));
        }
    }
}
