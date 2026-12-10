package io.github.davidr582.jobtracker.common;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Allgemeine Angaben für die API-Dokumentation.
 *
 * <p>Die Endpunkte selbst findet springdoc automatisch, indem es die Controller
 * ausliest. Hier ergänzen wir Titel, Beschreibung und die Anmeldung per JWT.
 *
 * <ul>
 *   <li>Swagger UI (zum Ausprobieren im Browser): /swagger-ui.html</li>
 *   <li>Maschinenlesbare Beschreibung (OpenAPI/JSON): /v3/api-docs</li>
 * </ul>
 */
@Configuration
public class OpenApiConfig {

    /** Name des Sicherheitsschemas, auf den sich die Endpunkte beziehen. */
    public static final String BEARER_AUTH = "bearerAuth";

    @Bean
    public OpenAPI jobTrackerOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Job-Tracker API")
                        .version("v1")
                        .description("""
                                REST-API zum Verwalten eigener Bewerbungen.

                                **Anmelden:** `POST /api/auth/login` ausführen, das `accessToken` \
                                kopieren, oben rechts auf *Authorize* klicken und einfügen. \
                                Danach schickt Swagger UI das Token bei jeder Anfrage mit. \
                                Demo-Konto im Profil `dev`: `demo@example.com` / `demo1234`.

                                Fehler werden einheitlich als Problem Details (RFC 9457) mit \
                                Content-Type `application/problem+json` geliefert.""")
                        .license(new License().name("MIT")))
                // Das Schema: "Authorization: Bearer <JWT>"
                .components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                // Standard für alle Endpunkte: Token nötig. Ausnahmen (Login, Registrieren)
                // heben das mit @SecurityRequirements() ohne Inhalt wieder auf.
                .addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
    }
}
