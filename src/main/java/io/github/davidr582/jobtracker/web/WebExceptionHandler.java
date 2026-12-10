package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;

/**
 * Fehlerbehandlung für die Weboberfläche: zeigt eine HTML-Seite statt JSON.
 *
 * <p>Der {@code GlobalExceptionHandler} der API gilt für alle Controller und antwortet
 * mit Problem-Details-JSON. Dieser hier ist auf das Paket {@code web} beschränkt und
 * hat Vorrang ({@code HIGHEST_PRECEDENCE}). So bekommt ein Browser-Nutzer bei einer
 * fremden oder gelöschten Bewerbung eine verständliche Seite, ein API-Client
 * weiterhin JSON.
 */
@ControllerAdvice(basePackageClasses = WebExceptionHandler.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(WebExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    ModelAndView notFound(ResourceNotFoundException e) {
        return page(HttpStatus.NOT_FOUND, "Nicht gefunden", e.getMessage());
    }

    @ExceptionHandler({BadRequestException.class, MethodArgumentTypeMismatchException.class})
    ModelAndView badRequest(Exception e) {
        return page(HttpStatus.BAD_REQUEST, "Ungültige Anfrage", "Die Anfrage enthält ungültige Werte.");
    }

    /** Alles Unerwartete: ins Log (mit Stacktrace), dem Nutzer nur eine allgemeine Meldung. */
    @ExceptionHandler(Exception.class)
    ModelAndView unexpected(Exception e) {
        log.error("Unerwarteter Fehler in der Weboberfläche", e);
        return page(HttpStatus.INTERNAL_SERVER_ERROR, "Fehler", "Etwas ist schiefgelaufen. Bitte später noch einmal versuchen.");
    }

    private static ModelAndView page(HttpStatus status, String title, String message) {
        ModelAndView mav = new ModelAndView("error");
        mav.setStatus(status);
        mav.addObject("status", status.value());
        mav.addObject("title", title);
        mav.addObject("message", message);
        return mav;
    }
}
