package io.github.davidr582.jobtracker.demo;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * "Demo ausprobieren": meldet den Besucher mit einem Klick als Demo-Nutzer an.
 *
 * <p>Sonst erledigt das der Login-Filter von Spring Security nach der Passwortprüfung.
 * Hier gibt es kein Passwort, darum machen wir die zwei Schritte selbst:
 * <ol>
 *   <li>ein "angemeldet"-Objekt (Authentication) in einen neuen SecurityContext legen,</li>
 *   <li>diesen Context in der Session speichern, damit er für die nächsten Seiten gilt.</li>
 * </ol>
 *
 * <p><b>Session Fixation:</b> Vor der Anmeldung bekommt die Session eine neue ID. Sonst
 * könnte ein Angreifer, der einem Opfer vorher eine ihm bekannte Session-ID
 * untergeschoben hat, danach mit dieser ID angemeldet weitersurfen. (Beim normalen
 * Login macht Spring Security das automatisch.)
 *
 * <p>Nur POST mit CSRF-Token: Ein Link oder Bild auf einer fremden Seite kann niemanden
 * ungefragt in das Demo-Konto "einloggen".
 */
@Controller
@ConditionalOnBooleanProperty("jobtracker.demo.enabled")
public class DemoLoginController {

    private final DemoDataService demoData;
    private final UserDetailsService userDetailsService;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();
    private final SecurityContextRepository contextRepository = new HttpSessionSecurityContextRepository();

    public DemoLoginController(DemoDataService demoData, UserDetailsService userDetailsService) {
        this.demoData = demoData;
        this.userDetailsService = userDetailsService;
    }

    @PostMapping("/demo")
    String loginAsDemo(HttpServletRequest request, HttpServletResponse response) {
        UserDetails demo = userDetailsService.loadUserByUsername(demoData.email());

        request.getSession();          // Session sicherstellen ...
        request.changeSessionId();     // ... und ihr eine neue ID geben (Session Fixation)

        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(demo, null, demo.getAuthorities()));
        contextHolder.setContext(context);
        contextRepository.saveContext(context, request, response);
        return "redirect:/board";
    }
}
