package io.github.davidr582.jobtracker;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Integrationstest: die KOMPLETTE Anwendung (Controller → Service → Repository →
 * PostgreSQL im Container) in einem realistischen Ablauf.
 *
 * <p>Ersetzt den generierten "contextLoads"-Test: Startet die App nicht, schlägt
 * dieser Test ebenfalls fehl, prüft aber zusätzlich echtes Verhalten.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, JobTrackerIntegrationTest.FixedClockConfig.class})
class JobTrackerIntegrationTest {

    /** Ersetzt die echte Uhr: "heute" ist im Test immer der 10.12.2026. */
    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    private MockMvcTester mvc;

    @Test
    void fullApplicationLifecycle() throws Exception {
        // 1. Firma anlegen
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Integration GmbH", "location": "Leipzig"}
                """), HttpStatus.CREATED);

        // 2. Bewerbung anlegen → Status WISHLIST
        MvcTestResult created = send("POST", "/api/applications", """
                {"position": "Backend Developer", "companyId": %d}
                """.formatted(companyId));
        long applicationId = idOf(created, HttpStatus.CREATED);
        assertThat(created).bodyJson().extractingPath("$.status").isEqualTo("WISHLIST");

        // 3. Beworben → appliedOn wird auf "heute" (feste Uhr) gesetzt
        assertThat(changeStatus(applicationId, "APPLIED"))
                .hasStatusOk()
                .bodyJson().extractingPath("$.appliedOn").isEqualTo("2026-12-10");

        // 4. Interview eingeladen
        assertThat(changeStatus(applicationId, "INTERVIEW")).hasStatusOk();

        // 5. Zurück zu WISHLIST ist verboten → 409
        assertThat(changeStatus(applicationId, "WISHLIST")).hasStatus(HttpStatus.CONFLICT);

        // 6. Filter findet die Bewerbung
        assertThat(mvc.get().uri("/api/applications?status=INTERVIEW&companyId=" + companyId))
                .hasStatusOk()
                .bodyJson().extractingPath("$.page.totalElements").isEqualTo(1);

        // 7. ... ebenso der Firmen-Endpunkt
        assertThat(mvc.get().uri("/api/companies/" + companyId + "/applications"))
                .hasStatusOk()
                .bodyJson().extractingPath("$.content[0].position").isEqualTo("Backend Developer");

        // 8. Firma mit Bewerbung kann nicht gelöscht werden
        assertThat(mvc.delete().uri("/api/companies/" + companyId)).hasStatus(HttpStatus.CONFLICT);

        // 9. Erst Bewerbung, dann Firma löschen
        assertThat(mvc.delete().uri("/api/applications/" + applicationId)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(mvc.delete().uri("/api/companies/" + companyId)).hasStatus(HttpStatus.NO_CONTENT);

        // 10. Beides ist weg
        assertThat(mvc.get().uri("/api/applications/" + applicationId)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/companies/" + companyId)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void updateCompanyAndApplicationWithPut() throws Exception {
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Vorher GmbH", "website": "https://vorher.example"}
                """), HttpStatus.CREATED);
        long applicationId = idOf(send("POST", "/api/applications", """
                {"position": "Dev", "companyId": %d, "notes": "Notiz"}
                """.formatted(companyId)), HttpStatus.CREATED);

        assertThat(send("PUT", "/api/companies/" + companyId, """
                {"name": "Nachher GmbH", "location": "Köln"}
                """))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.name", n -> assertThat(n).asString().isEqualTo("Nachher GmbH"))
                .hasPathSatisfying("$.website", w -> assertThat(w).isNull());

        assertThat(send("PUT", "/api/applications/" + applicationId, """
                {"position": "Senior Dev", "companyId": %d}
                """.formatted(companyId)))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.position", p -> assertThat(p).asString().isEqualTo("Senior Dev"))
                .hasPathSatisfying("$.company.name", n -> assertThat(n).asString().isEqualTo("Nachher GmbH"))
                .hasPathSatisfying("$.notes", n -> assertThat(n).isNull());
    }

    @Test
    void unknownSortProperty_returns400() {
        assertThat(mvc.get().uri("/api/applications?sort=gibtsNicht"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo("Unbekanntes Feld: 'gibtsNicht'");
    }

    @Test
    void openApiDocumentation_listsAllEndpoints() {
        assertThat(mvc.get().uri("/v3/api-docs"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.info.title", t -> assertThat(t).asString().isEqualTo("Job-Tracker API"))
                .hasPathSatisfying("$.paths", paths -> assertThat(paths).asMap().containsOnlyKeys(
                        "/api/applications",
                        "/api/applications/{id}",
                        "/api/applications/{id}/status",
                        "/api/companies",
                        "/api/companies/{id}",
                        "/api/companies/{companyId}/applications"));
    }

    @Test
    void swaggerUi_isReachable() {
        // /swagger-ui.html leitet auf die eigentliche Seite weiter
        assertThat(mvc.get().uri("/swagger-ui.html")).hasStatus3xxRedirection();
        assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatusOk();
    }

    private MvcTestResult send(String method, String uri, String json) {
        var request = switch (method) {
            case "POST" -> mvc.post();
            case "PUT" -> mvc.put();
            case "PATCH" -> mvc.patch();
            default -> throw new IllegalArgumentException(method);
        };
        return request.uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private MvcTestResult changeStatus(long applicationId, String status) {
        return send("PATCH", "/api/applications/" + applicationId + "/status", """
                {"status": "%s"}
                """.formatted(status));
    }

    /** Prüft den Statuscode und liest die "id" aus der JSON-Antwort. */
    private static long idOf(MvcTestResult result, HttpStatus expected) throws Exception {
        assertThat(result).hasStatus(expected);
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }
}
