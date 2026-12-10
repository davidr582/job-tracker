package io.github.davidr582.jobtracker.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Von welchen Web-Adressen ("Origins") ein Browser unsere API aufrufen darf.
 *
 * <p>Beispiel: {@code jobtracker.cors.allowed-origins=http://localhost:5173,https://jobs.example.com}
 *
 * @param allowedOrigins exakte Origins (Schema + Host + Port), keine Platzhalter.
 *                       Leer bedeutet: kein fremder Origin ist erlaubt.
 */
@ConfigurationProperties(prefix = "jobtracker.cors")
public record CorsProperties(List<String> allowedOrigins) {

    public CorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }
}
