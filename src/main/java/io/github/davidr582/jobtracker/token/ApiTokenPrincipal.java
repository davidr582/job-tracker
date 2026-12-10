package io.github.davidr582.jobtracker.token;

/**
 * "Wer ist angemeldet?", wenn die Anfrage ein API-Token mitbringt.
 *
 * <p>{@link #getSubject()} heißt absichtlich so wie beim JWT ({@code Jwt.getSubject()}):
 * {@code @CurrentUserId} liest die Nutzer-ID per {@code subject} aus dem angemeldeten
 * Nutzer. So funktionieren alle Controller mit beiden Ausweisarten, ohne dass sie
 * wissen müssen, welche gerade benutzt wurde.
 */
public record ApiTokenPrincipal(Long userId, Long tokenId, String tokenName) {

    public String getSubject() {
        return userId.toString();
    }
}
