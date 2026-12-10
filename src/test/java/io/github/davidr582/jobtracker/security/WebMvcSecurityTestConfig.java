package io.github.davidr582.jobtracker.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import io.github.davidr582.jobtracker.common.ClockConfig;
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
@Import({SecurityConfig.class, JwtConfig.class, ClockConfig.class})
public class WebMvcSecurityTestConfig {

    public static final long USER_ID = 1L;

    @Bean
    MockMvcBuilderCustomizer authenticateAsTestUser() {
        return builder -> builder.defaultRequest(get("/").with(jwt()
                .jwt(token -> token.subject(String.valueOf(USER_ID)))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"))));
    }
}
