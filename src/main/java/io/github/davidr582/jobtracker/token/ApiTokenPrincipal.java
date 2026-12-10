package io.github.davidr582.jobtracker.token;

import java.io.Serializable;

/**
 * "Wer ist angemeldet?", wenn die Anfrage ein API-Token mitbringt.
 *
 * <p>{@link #getSubject()} heißt absichtlich so wie beim JWT ({@code Jwt.getSubject()}):
 * {@code @CurrentUserId} liest die Nutzer-ID per {@code subject} aus dem angemeldeten
 * Nutzer. So funktionieren alle Controller mit beiden Ausweisarten, ohne dass sie
 * wissen müssen, welche gerade benutzt wurde.
 *
 * <p>{@link Serializable}, weil Spring Security die Anmeldung samt Principal
 * serialisierbar erwartet (z. B. falls sie einmal in einer Session landet).
 */
public record ApiTokenPrincipal(Long userId, Long tokenId, String tokenName) implements Serializable {

    public String getSubject() {
        return userId.toString();
    }
}
