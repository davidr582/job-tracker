package io.github.davidr582.jobtracker.token;

import java.io.Serial;
import java.util.Collection;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

/**
 * Eine erfolgreiche Anmeldung per API-Token, so wie Spring Security sie im
 * Sicherheitskontext ablegt. Die Authorities sind die Scopes des Tokens
 * (z. B. {@code SCOPE_suggestions:write}), aber keine Rolle wie {@code ROLE_USER}:
 * Daran erkennen die Regeln in der SecurityConfig, dass hier nur ein eingeschränktes
 * Token spricht.
 */
public class ApiTokenAuthentication extends AbstractAuthenticationToken {

    @Serial
    private static final long serialVersionUID = 1L;

    private final ApiTokenPrincipal principal;

    ApiTokenAuthentication(ApiTokenPrincipal principal, Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.principal = principal;
        setAuthenticated(true);
    }

    /** Das Token selbst behalten wir nach der Prüfung nicht im Speicher. */
    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public ApiTokenPrincipal getPrincipal() {
        return principal;
    }

    @Override
    public String getName() {
        return principal.getSubject();
    }
}
