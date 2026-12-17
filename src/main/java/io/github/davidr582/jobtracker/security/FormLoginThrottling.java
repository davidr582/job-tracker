package io.github.davidr582.jobtracker.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Optional;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Verbindet den {@link LoginAttemptService} mit dem Login-Formular der Weboberfläche.
 *
 * <ul>
 *   <li>{@link #filter()} läuft VOR der Passwortprüfung: Ist gesperrt, geht es sofort
 *       zurück zur Login-Seite, ohne das Passwort überhaupt anzusehen.</li>
 *   <li>{@link #failureHandler()} und {@link #successHandler} zählen das Ergebnis.</li>
 * </ul>
 *
 * <p><b>Achtung, Falle:</b> Der Filter ist bewusst KEINE Spring-Bean. Spring Boot würde
 * jede Filter-Bean automatisch für ALLE Anfragen in den Webserver hängen, zusätzlich zur
 * Sicherheitskette. Darum erzeugt diese Klasse ihn nur und SecurityConfig baut ihn ein
 * (dieselbe Falle wie beim ApiTokenAuthenticationProvider, siehe README "Learnings").
 */
@Component
public class FormLoginThrottling {

    private final LoginAttemptService attempts;

    public FormLoginThrottling(LoginAttemptService attempts) {
        this.attempts = attempts;
    }

    public OncePerRequestFilter filter() {
        return new OncePerRequestFilter() {
            /**
             * Nur für das Absenden des Login-Formulars. Bewusst über die URI statt
             * getServletPath(): Was dort steht, hängt von der Einrichtung des Servers ab
             * (MockMvc in den Tests liefert z. B. einen leeren Servlet-Pfad).
             */
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                String path = request.getRequestURI().substring(request.getContextPath().length());
                return !("POST".equals(request.getMethod()) && "/login".equals(path));
            }

            @Override
            protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                            FilterChain chain) throws ServletException, IOException {
                Optional<Duration> locked = attempts.lockedFor(email(request), request.getRemoteAddr());
                if (locked.isPresent()) {
                    redirectLocked(request, response, locked.get());
                    return;   // Kette abbrechen: Das Passwort wird gar nicht erst geprüft
                }
                chain.doFilter(request, response);
            }
        };
    }

    public AuthenticationFailureHandler failureHandler() {
        return (request, response, exception) -> {
            attempts.loginFailed(email(request), request.getRemoteAddr());
            // War das der Versuch, der zur Sperre führt? Dann gleich Bescheid sagen.
            Optional<Duration> locked = attempts.lockedFor(email(request), request.getRemoteAddr());
            if (locked.isPresent()) {
                redirectLocked(request, response, locked.get());
            } else {
                response.sendRedirect(request.getContextPath() + "/login?error");
            }
        };
    }

    /** Zählt den Erfolg und leitet weiter wie vorher: zur ursprünglich gewollten Seite oder zum Board. */
    public AuthenticationSuccessHandler successHandler(String defaultTargetUrl) {
        SavedRequestAwareAuthenticationSuccessHandler delegate = new SavedRequestAwareAuthenticationSuccessHandler();
        delegate.setDefaultTargetUrl(defaultTargetUrl);
        return (request, response, authentication) -> {
            attempts.loginSucceeded(email(request), request.getRemoteAddr());
            delegate.onAuthenticationSuccess(request, response, authentication);
        };
    }

    private static String email(HttpServletRequest request) {
        return request.getParameter("email");
    }

    private static void redirectLocked(HttpServletRequest request, HttpServletResponse response, Duration locked)
            throws IOException {
        response.sendRedirect(request.getContextPath() + "/login?locked=" + LoginAttemptService.minutesLeft(locked));
    }
}
