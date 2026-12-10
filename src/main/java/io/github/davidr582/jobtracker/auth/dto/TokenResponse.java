package io.github.davidr582.jobtracker.auth.dto;

/**
 * Antwort auf einen erfolgreichen Login. Das Format folgt dem OAuth2-Standard
 * (RFC 6749), den viele Clients schon kennen.
 *
 * @param accessToken das JWT, bei jeder weiteren Anfrage als
 *                    {@code Authorization: Bearer <accessToken>} mitschicken
 * @param tokenType   immer "Bearer" ("Inhaber"): Wer das Token hat, darf rein
 * @param expiresIn   Gültigkeit in Sekunden
 */
public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    public static TokenResponse bearer(String accessToken, long expiresIn) {
        return new TokenResponse(accessToken, "Bearer", expiresIn);
    }
}
