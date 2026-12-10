package io.github.davidr582.jobtracker.common;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Allgemeine Angaben für die API-Dokumentation.
 *
 * <p>Die Endpunkte selbst findet springdoc automatisch, indem es die Controller
 * ausliest. Hier ergänzen wir nur Titel und Beschreibung.
 *
 * <ul>
 *   <li>Swagger UI (zum Ausprobieren im Browser): /swagger-ui.html</li>
 *   <li>Maschinenlesbare Beschreibung (OpenAPI/JSON): /v3/api-docs</li>
 * </ul>
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI jobTrackerOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Job-Tracker API")
                .version("v1")
                .description("""
                        REST-API zum Verwalten eigener Bewerbungen.

                        Fehler werden einheitlich als Problem Details (RFC 9457) mit \
                        Content-Type `application/problem+json` geliefert.""")
                .license(new License().name("MIT")));
    }
}
