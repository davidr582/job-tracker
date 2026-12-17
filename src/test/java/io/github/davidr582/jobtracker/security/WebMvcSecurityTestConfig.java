package io.github.davidr582.jobtracker.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import io.github.davidr582.jobtracker.common.ClockConfig;
import io.github.davidr582.jobtracker.suggestion.SuggestionService;
import io.github.davidr582.jobtracker.token.ApiTokenService;
import java.util.Optional;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/**
 * Für {@code @WebMvcTest}s: lädt unsere echten Sicherheitsregeln und schickt bei
 * JEDER simulierten Anfrage automatisch ein Test-JWT für den Nutzer {@link #USER_ID} mit.
 *
 * <p>{@code jwt()} aus spring-security-test erzeugt kein echtes, signiertes Token.
 * Es legt direkt einen "angemeldeten" Nutzer in den Sicherheitskontext, als hätte
 * der Filter ein gültiges Token geprüft. Das echte Signieren und Prüfen testen
 * wir im Integrationstest.
 */
@TestConfiguration
// FormLoginThrottling + LoginAttemptService: die Web-Kette baut den Login-Schutz ein
@Import({SecurityConfig.class, JwtConfig.class, ClockConfig.class, FormLoginThrottling.class,
        LoginAttemptService.class})
public class WebMvcSecurityTestConfig {

    public static final long USER_ID = 1L;

    /**
     * Die SecurityConfig braucht auch den Service für API-Tokens. Im WebMvcTest gibt es
     * keine Datenbank, darum kennt dieser hier einfach kein einziges Token.
     */
    @Bean
    ApiTokenService apiTokenService() {
        ApiTokenService noTokens = Mockito.mock(ApiTokenService.class);
        Mockito.when(noTokens.authenticate(Mockito.anyString())).thenReturn(Optional.empty());
        return noTokens;
    }

    /**
     * {@code @WebMvcTest} lädt immer ALLE {@code @ControllerAdvice}s, also auch
     * CurrentUserAdvice (Zahl der offenen Vorschläge für die Navigation). Der braucht
     * diesen Service; hier genügt eine Attrappe, die API-Tests zeigen keine Navigation.
     */
    @Bean
    SuggestionService suggestionService() {
        return Mockito.mock(SuggestionService.class);
    }

    @Bean
    MockMvcBuilderCustomizer authenticateAsTestUser() {
        return builder -> builder.defaultRequest(get("/").with(jwt()
                .jwt(token -> token.subject(String.valueOf(USER_ID)))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"))));
    }
}
