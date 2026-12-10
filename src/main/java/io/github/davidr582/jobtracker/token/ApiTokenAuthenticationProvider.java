package io.github.davidr582.jobtracker.token;

import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;

/**
 * Der Teil von Spring Security, der API-Tokens prüft.
 *
 * <p>Der Filter für {@code Authorization: Bearer ...} packt das Token in ein
 * {@link BearerTokenAuthenticationToken} ("noch ungeprüft") und fragt einen
 * {@link AuthenticationProvider}: "Wer ist das?" Für JWTs gibt es den fertigen
 * JwtAuthenticationProvider, für unsere eigenen Tokens diesen hier. Welcher von beiden
 * gefragt wird, entscheidet die SecurityConfig am Präfix {@code jt_}.
 *
 * <p><b>Absichtlich kein {@code @Component}:</b> Findet Spring Security eine Bean vom Typ
 * AuthenticationProvider, baut es daraus den GLOBALEN Login, und der Login per Formular
 * (E-Mail + Passwort) würde nicht mehr funktionieren. Darum erzeugt die SecurityConfig
 * diesen Provider selbst und nur für die API-Kette.
 */
public class ApiTokenAuthenticationProvider implements AuthenticationProvider {

    private final ApiTokenService tokens;

    public ApiTokenAuthenticationProvider(ApiTokenService tokens) {
        this.tokens = tokens;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String token = ((BearerTokenAuthenticationToken) authentication).getToken();
        // Die Exception wird zu 401 (siehe GlobalExceptionHandler), ohne Details nach außen.
        return tokens.authenticate(token)
                .orElseThrow(() -> new InvalidBearerTokenException("API-Token unbekannt, abgelaufen oder widerrufen"));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return BearerTokenAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
