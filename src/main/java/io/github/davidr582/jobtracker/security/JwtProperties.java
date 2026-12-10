package io.github.davidr582.jobtracker.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Einstellungen für die JWT-Tokens, aus den Properties mit Präfix "jobtracker.jwt".
 *
 * <p>{@code @ConfigurationProperties} bindet z. B. {@code jobtracker.jwt.expiration=1h}
 * an das Feld {@code expiration}. Dank {@code @Validated} startet die App gar nicht
 * erst, wenn z. B. das Secret fehlt. Ein Fehler beim Start ist viel besser als
 * ein Fehler beim ersten Login.
 *
 * @param secret     Base64-kodierter Schlüssel, mindestens 256 Bit. Im Betrieb nur
 *                   über die Umgebungsvariable JOBTRACKER_JWT_SECRET setzen.
 * @param expiration wie lange ein Token gültig ist
 * @param issuer     Aussteller ("iss"), wird beim Prüfen eines Tokens verglichen
 */
@Validated
@ConfigurationProperties(prefix = "jobtracker.jwt")
public record JwtProperties(
        @NotBlank String secret,
        @NotNull Duration expiration,
        @NotBlank String issuer
) {
}
