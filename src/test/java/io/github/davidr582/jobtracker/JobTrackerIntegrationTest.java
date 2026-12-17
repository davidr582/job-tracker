package io.github.davidr582.jobtracker;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Integrationstest: die KOMPLETTE Anwendung (Security-Filter → Controller → Service
 * → Repository → PostgreSQL im Container) in realistischen Abläufen.
 *
 * <p>Hier laufen echte Tokens: Jeder Test registriert einen eigenen Nutzer, meldet
 * sich an und schickt das signierte JWT bei jeder Anfrage mit, genau wie später
 * das Frontend.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, FixedClockTestConfig.class})
class JobTrackerIntegrationTest {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /** "Bearer eyJ..." des Nutzers, der im aktuellen Test angemeldet ist. */
    private String bearer;

    @BeforeEach
    void registerAndLogin() throws Exception {
        bearer = registerAndLogin(uniqueEmail());
    }

    // ------------------------------------------------------------------ Fachlicher Ablauf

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

        // 5b. Die Historie kennt beide erlaubten Wechsel, aber nicht den verbotenen
        assertThat(get("/api/applications/" + applicationId + "/history"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$[*].to", to -> assertThat(to).asArray().containsExactly("APPLIED", "INTERVIEW"))
                .hasPathSatisfying("$[0].from", from -> assertThat(from).asString().isEqualTo("WISHLIST"))
                .hasPathSatisfying("$[0].changedAt", at -> assertThat(at).asString().isEqualTo("2026-12-10T10:00:00Z"));

        // 5c. Verklickt: "Absage" lässt sich zurücknehmen, und der Eintrag verschwindet aus der Historie
        assertThat(changeStatus(applicationId, "REJECTED")).hasStatusOk();
        assertThat(send("POST", "/api/applications/" + applicationId + "/status/undo", ""))
                .hasStatusOk()
                .bodyJson().extractingPath("$.status").isEqualTo("INTERVIEW");
        assertThat(get("/api/applications/" + applicationId + "/history"))
                .bodyJson()
                .hasPathSatisfying("$[*].to", to -> assertThat(to).asArray().containsExactly("APPLIED", "INTERVIEW"));

        // 6. Filter findet die Bewerbung
        assertThat(get("/api/applications?status=INTERVIEW&companyId=" + companyId))
                .hasStatusOk()
                .bodyJson().extractingPath("$.page.totalElements").isEqualTo(1);

        // 7. ... ebenso der Firmen-Endpunkt
        assertThat(get("/api/companies/" + companyId + "/applications"))
                .hasStatusOk()
                .bodyJson().extractingPath("$.content[0].position").isEqualTo("Backend Developer");

        // 8. Firma mit Bewerbung kann nicht gelöscht werden
        assertThat(delete("/api/companies/" + companyId)).hasStatus(HttpStatus.CONFLICT);

        // 9. Erst Bewerbung, dann Firma löschen
        assertThat(delete("/api/applications/" + applicationId)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(delete("/api/companies/" + companyId)).hasStatus(HttpStatus.NO_CONTENT);

        // 10. Beides ist weg
        assertThat(get("/api/applications/" + applicationId)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get("/api/companies/" + companyId)).hasStatus(HttpStatus.NOT_FOUND);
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
        assertThat(get("/api/applications?sort=gibtsNicht"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo("Unbekanntes Feld: 'gibtsNicht'");
    }

    @Test
    void optimisticLocking_versionIncreases_andStaleVersionGives409() throws Exception {
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Version GmbH"}
                """), HttpStatus.CREATED);
        long applicationId = idOf(send("POST", "/api/applications", """
                {"position": "Dev", "companyId": %d}
                """.formatted(companyId)), HttpStatus.CREATED);
        assertThat(get("/api/applications/" + applicationId)).bodyJson().extractingPath("$.version").isEqualTo(0);

        // Statuswechsel mit passender Version → erlaubt, Version steigt auf 1
        assertThat(send("PATCH", "/api/applications/" + applicationId + "/status", """
                {"status": "APPLIED", "version": 0}
                """)).hasStatusOk().bodyJson().extractingPath("$.version").isEqualTo(1);

        // Ein zweiter Tab hat noch Version 0 im Formular → 409, nichts wird überschrieben
        assertThat(send("PUT", "/api/applications/" + applicationId, """
                {"position": "Überschrieben?", "companyId": %d, "version": 0}
                """.formatted(companyId)))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.title", t -> assertThat(t).asString().isEqualTo("Zwischenzeitlich geändert"))
                .hasPathSatisfying("$.currentVersion", v -> assertThat(v).asNumber().isEqualTo(1));
        assertThat(get("/api/applications/" + applicationId)).bodyJson().extractingPath("$.position").isEqualTo("Dev");

        // Firma genauso
        assertThat(send("PUT", "/api/companies/" + companyId, """
                {"name": "Version GmbH", "location": "Halle", "version": 7}
                """)).hasStatus(HttpStatus.CONFLICT);
        assertThat(send("PUT", "/api/companies/" + companyId, """
                {"name": "Version GmbH", "location": "Halle", "version": 0}
                """)).hasStatusOk().bodyJson().extractingPath("$.version").isEqualTo(1);
    }

    @Test
    void sourceAndTags_canBeSetFilteredAndCounted() throws Exception {
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Tag GmbH"}
                """), HttpStatus.CREATED);
        long remoteJob = idOf(send("POST", "/api/applications", """
                {"position": "Remote Dev", "companyId": %d, "source": "LINKEDIN", "tags": [" Remote ", "Java"]}
                """.formatted(companyId)), HttpStatus.CREATED);
        idOf(send("POST", "/api/applications", """
                {"position": "Büro Dev", "companyId": %d, "source": "REFERRAL", "tags": ["java"]}
                """.formatted(companyId)), HttpStatus.CREATED);

        assertThat(get("/api/applications/" + remoteJob)).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.source", s -> assertThat(s).asString().isEqualTo("LINKEDIN"))
                .hasPathSatisfying("$.tags", tags -> assertThat(tags).asArray().containsExactly("java", "remote"));

        assertThat(get("/api/applications?tag=REMOTE")).hasStatusOk().bodyJson()
                .extractingPath("$.content[*].position").asArray().containsExactly("Remote Dev");
        assertThat(get("/api/applications?source=REFERRAL")).hasStatusOk().bodyJson()
                .extractingPath("$.content[*].position").asArray().containsExactly("Büro Dev");

        assertThat(get("/api/tags")).hasStatusOk().bodyJson()
                .hasPathSatisfying("$[0].name", n -> assertThat(n).asString().isEqualTo("java"))
                .hasPathSatisfying("$[0].count", c -> assertThat(c).asNumber().isEqualTo(2))
                .hasPathSatisfying("$[1].name", n -> assertThat(n).asString().isEqualTo("remote"));

        // PUT ersetzt die Tags komplett
        assertThat(send("PUT", "/api/applications/" + remoteJob, """
                {"position": "Remote Dev", "companyId": %d, "tags": ["kotlin"]}
                """.formatted(companyId))).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.tags", tags -> assertThat(tags).asArray().containsExactly("kotlin"))
                .hasPathSatisfying("$.source", s -> assertThat(s).isNull());

        // Ungültig: leeres Tag, unbekannte Quelle
        assertThat(send("POST", "/api/applications", """
                {"position": "X", "companyId": %d, "tags": [" "]}
                """.formatted(companyId))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send("POST", "/api/applications", """
                {"position": "X", "companyId": %d, "source": "BRIEFTAUBE"}
                """.formatted(companyId))).hasStatus(HttpStatus.BAD_REQUEST);

        // Ein anderer Nutzer sieht keine fremden Tags
        bearer = registerAndLogin(uniqueEmail());
        assertThat(get("/api/tags")).hasStatusOk().bodyJson().extractingPath("$").asArray().isEmpty();
    }

    // ------------------------------------------------------------------ Interviews

    @Test
    void interviews_fullLifecycle_andDeletedWithTheirApplication() throws Exception {
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Interview GmbH"}
                """), HttpStatus.CREATED);
        long applicationId = idOf(send("POST", "/api/applications", """
                {"position": "Dev", "companyId": %d, "status": "INTERVIEW"}
                """.formatted(companyId)), HttpStatus.CREATED);
        String base = "/api/applications/" + applicationId + "/interviews";

        MvcTestResult created = send("POST", base, """
                {"scheduledAt": "2026-12-15T10:00:00+01:00", "type": "VIDEO", "location": "Teams"}
                """);
        long interviewId = idOf(created, HttpStatus.CREATED);
        assertThat(created)
                .hasHeader("Location", "http://localhost" + base + "/" + interviewId)
                .bodyJson().extractingPath("$.scheduledAt").isEqualTo("2026-12-15T09:00:00Z");

        // Ein früherer Termin erscheint in der Liste zuerst
        idOf(send("POST", base, """
                {"scheduledAt": "2026-12-12T14:00:00Z", "type": "PHONE"}
                """), HttpStatus.CREATED);
        assertThat(get(base)).hasStatusOk().bodyJson()
                .extractingPath("$[*].type").asArray().containsExactly("PHONE", "VIDEO");

        assertThat(send("PUT", base + "/" + interviewId, """
                {"scheduledAt": "2026-12-16T10:00:00Z", "type": "ON_SITE", "location": "Leipzig", "version": 0}
                """)).hasStatusOk().bodyJson().extractingPath("$.version").isEqualTo(1);

        // Ungültig: Typ fehlt, Zeit ohne Zeitzone
        assertThat(send("POST", base, """
                {"scheduledAt": "2026-12-15T10:00:00Z"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send("POST", base, """
                {"scheduledAt": "2026-12-15T10:00:00", "type": "PHONE"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);

        // Fremder Nutzer: weder lesen noch anlegen
        String owner = bearer;
        bearer = registerAndLogin(uniqueEmail());
        assertThat(get(base)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(base + "/" + interviewId)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send("POST", base, """
                {"scheduledAt": "2026-12-15T10:00:00Z", "type": "PHONE"}
                """)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(delete(base + "/" + interviewId)).hasStatus(HttpStatus.NOT_FOUND);
        bearer = owner;

        // Einzeln löschen ...
        assertThat(delete(base + "/" + interviewId)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(base + "/" + interviewId)).hasStatus(HttpStatus.NOT_FOUND);
        // ... oder mit der Bewerbung (ON DELETE CASCADE räumt das übrige Interview mit weg)
        assertThat(delete("/api/applications/" + applicationId)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(base)).hasStatus(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------------------------ Aktivitäten

    @Test
    void activities_createListValidateIsolateDelete() throws Exception {
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Aktivitäten GmbH"}
                """), HttpStatus.CREATED);
        long applicationId = idOf(send("POST", "/api/applications", """
                {"position": "Dev", "companyId": %d, "status": "APPLIED"}
                """.formatted(companyId)), HttpStatus.CREATED);
        String base = "/api/applications/" + applicationId + "/activities";

        MvcTestResult created = send("POST", base, """
                {"occurredOn": "2026-12-01", "type": "CALL", "text": "  Recruiterin angerufen  "}
                """);
        long activityId = idOf(created, HttpStatus.CREATED);
        assertThat(created)
                .hasHeader("Location", "http://localhost" + base + "/" + activityId)
                .bodyJson().extractingPath("$.text").isEqualTo("Recruiterin angerufen");   // Leerzeichen weg

        // Neueste zuerst
        idOf(send("POST", base, """
                {"occurredOn": "2026-12-05", "type": "NOTE", "text": "Gehalt recherchiert"}
                """), HttpStatus.CREATED);
        assertThat(get(base)).hasStatusOk().bodyJson()
                .extractingPath("$[*].type").asArray().containsExactly("NOTE", "CALL");

        // Ungültig: Text leer, Datum in der Zukunft, Typ fehlt
        assertThat(send("POST", base, """
                {"occurredOn": "2026-12-01", "type": "CALL", "text": " "}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send("POST", base, """
                {"occurredOn": "2099-01-01", "type": "CALL", "text": "Zukunft"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(send("POST", base, """
                {"occurredOn": "2026-12-01", "text": "ohne Typ"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);

        // Fremder Nutzer: weder lesen noch anlegen noch löschen
        String owner = bearer;
        bearer = registerAndLogin(uniqueEmail());
        assertThat(get(base)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send("POST", base, """
                {"occurredOn": "2026-12-01", "type": "CALL", "text": "fremd"}
                """)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(delete(base + "/" + activityId)).hasStatus(HttpStatus.NOT_FOUND);
        bearer = owner;

        assertThat(delete(base + "/" + activityId)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(delete(base + "/" + activityId)).hasStatus(HttpStatus.NOT_FOUND);
        // Mit der Bewerbung verschwinden auch die übrigen Einträge (ON DELETE CASCADE)
        assertThat(delete("/api/applications/" + applicationId)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(base)).hasStatus(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------------------------ Kontakte

    @Test
    void contacts_crudValidationIsolation_andDeletedWithTheirCompany() throws Exception {
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Kontakt GmbH"}
                """), HttpStatus.CREATED);
        String base = "/api/companies/" + companyId + "/contacts";

        long erika = idOf(send("POST", base, """
                {"name": "Erika Muster", "role": "Recruiterin", "email": "erika@example.com", "phone": "+49 341 123456"}
                """), HttpStatus.CREATED);
        idOf(send("POST", base, """
                {"name": "Anton Beispiel", "role": "Teamlead"}
                """), HttpStatus.CREATED);
        assertThat(get(base)).hasStatusOk().bodyJson()
                .extractingPath("$[*].name").asArray().containsExactly("Anton Beispiel", "Erika Muster");

        assertThat(send("PUT", base + "/" + erika, """
                {"name": "Erika Muster", "role": "Head of HR", "version": 0}
                """)).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.role", r -> assertThat(r).asString().isEqualTo("Head of HR"))
                .hasPathSatisfying("$.email", e -> assertThat(e).isNull());

        // Ungültig: kaputte E-Mail und Buchstaben in der Telefonnummer → 2 Feldfehler
        assertThat(send("POST", base, """
                {"name": "X", "email": "keine-mail", "phone": "ruf mich an"}
                """)).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors").asArray().hasSize(2);

        // Fremder Nutzer
        String owner = bearer;
        bearer = registerAndLogin(uniqueEmail());
        assertThat(get(base)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get(base + "/" + erika)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(send("PUT", base + "/" + erika, """
                {"name": "Gekapert"}
                """)).hasStatus(HttpStatus.NOT_FOUND);
        bearer = owner;

        assertThat(delete(base + "/" + erika)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(base + "/" + erika)).hasStatus(HttpStatus.NOT_FOUND);

        // Eine Firma mit Kontakten (aber ohne Bewerbungen) darf gelöscht werden,
        // ihre Kontakte verschwinden mit (ON DELETE CASCADE)
        assertThat(delete("/api/companies/" + companyId)).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(get(base)).hasStatus(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------------------------ Statistik

    @Test
    void stats_reflectOwnApplicationsOnly() throws Exception {
        long companyId = idOf(send("POST", "/api/companies", """
                {"name": "Statistik GmbH"}
                """), HttpStatus.CREATED);
        // Heute (feste Uhr) ist Donnerstag, der 10.12.2026
        long withResponse = idOf(send("POST", "/api/applications", """
                {"position": "A", "companyId": %d, "source": "LINKEDIN", "appliedOn": "2026-12-03"}
                """.formatted(companyId)), HttpStatus.CREATED);
        idOf(send("POST", "/api/applications", """
                {"position": "B", "companyId": %d, "status": "APPLIED", "appliedOn": "2026-12-08"}
                """.formatted(companyId)), HttpStatus.CREATED);
        idOf(send("POST", "/api/applications", """
                {"position": "C", "companyId": %d}
                """.formatted(companyId)), HttpStatus.CREATED);
        // A: Merkliste → beworben (Datum bleibt 03.12.) → heute Interview = 7 Tage bis zur Rückmeldung
        assertThat(changeStatus(withResponse, "APPLIED")).hasStatusOk();
        assertThat(changeStatus(withResponse, "INTERVIEW")).hasStatusOk();

        assertThat(get("/api/stats?weeks=2")).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.totalApplications", v -> assertThat(v).asNumber().isEqualTo(3))
                .hasPathSatisfying("$.byStatus.WISHLIST", v -> assertThat(v).asNumber().isEqualTo(1))
                .hasPathSatisfying("$.byStatus.OFFER", v -> assertThat(v).asNumber().isEqualTo(0))
                .hasPathSatisfying("$.sentApplications", v -> assertThat(v).asNumber().isEqualTo(2))
                .hasPathSatisfying("$.responseRate", v -> assertThat(v).asNumber().isEqualTo(0.5))
                .hasPathSatisfying("$.averageDaysToFirstResponse", v -> assertThat(v).asNumber().isEqualTo(7.0))
                .hasPathSatisfying("$.applicationsPerWeek[*].weekStart",
                        v -> assertThat(v).asArray().containsExactly("2026-11-30", "2026-12-07"))
                .hasPathSatisfying("$.applicationsPerWeek[*].count", v -> assertThat(v).asArray().containsExactly(1, 1))
                .hasPathSatisfying("$.bySource[*].source", v -> assertThat(v).asArray().containsExactly("LINKEDIN", null));

        assertThat(get("/api/stats?weeks=0")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(get("/api/stats?weeks=53")).hasStatus(HttpStatus.BAD_REQUEST);

        // Ein anderer Nutzer sieht nur seine eigenen (keine) Zahlen
        bearer = registerAndLogin(uniqueEmail());
        assertThat(get("/api/stats")).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.totalApplications", v -> assertThat(v).asNumber().isEqualTo(0))
                .hasPathSatisfying("$.responseRate", v -> assertThat(v).isNull())
                .hasPathSatisfying("$.applicationsPerWeek", v -> assertThat(v).asArray().hasSize(12));
    }

    // ------------------------------------------------------------------ Anmeldung

    @Test
    void register_returnsAccountWithoutPassword_andMeShowsIt() {
        String email = uniqueEmail();
        assertThat(mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email.toUpperCase(), "geheim123")))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                // E-Mail wird klein geschrieben gespeichert
                .hasPathSatisfying("$.email", e -> assertThat(e).asString().isEqualTo(email))
                .hasPathSatisfying("$.role", r -> assertThat(r).asString().isEqualTo("USER"))
                // Das Passwort (auch nicht der Hash) darf NIE in einer Antwort auftauchen
                .doesNotHavePath("$.password")
                .doesNotHavePath("$.passwordHash");

        assertThat(mvc.get().uri("/api/auth/me").header(HttpHeaders.AUTHORIZATION, login(email, "geheim123")))
                .hasStatusOk()
                .bodyJson().extractingPath("$.email").isEqualTo(email);
    }

    @Test
    void register_sameEmailTwice_returns409() {
        String email = uniqueEmail();
        assertThat(register(email, "geheim123")).hasStatus(HttpStatus.CREATED);
        assertThat(register(email.toUpperCase(), "anderes123")).hasStatus(HttpStatus.CONFLICT);
    }

    @Test
    void register_invalidInput_returns400() {
        assertThat(register("keine-email", "kurz"))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.errors").asArray().hasSize(2);
    }

    @Test
    void register_passwordLongerThan72Bytes_returns400() {
        // 40 Zeichen, aber 80 Byte: "ä" braucht in UTF-8 zwei Byte
        assertThat(register(uniqueEmail(), "ä".repeat(40)))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").asString().contains("72 Byte");
    }

    @Test
    void login_afterFiveWrongPasswords_answers429_evenForTheRightPassword() {
        String email = uniqueEmail();
        assertThat(register(email, "geheim123")).hasStatus(HttpStatus.CREATED);
        String ip = "192.0.2.10";   // eigene IP, damit andere Tests nicht mitzählen

        for (int i = 0; i < 5; i++) {
            assertThat(loginFrom(ip, email, "falsch123")).hasStatus(HttpStatus.UNAUTHORIZED);
        }

        assertThat(loginFrom(ip, email, "geheim123"))
                .hasStatus(HttpStatus.TOO_MANY_REQUESTS)
                .hasHeader("Retry-After", "900")   // 15 Minuten (feste Test-Uhr)
                .bodyJson()
                .hasPathSatisfying("$.title", t -> assertThat(t).asString().isEqualTo("Zu viele Versuche"))
                .hasPathSatisfying("$.detail", d -> assertThat(d).asString().contains("15 Minuten"));
        // Dasselbe Konto von einer anderen IP: geht
        assertThat(loginFrom("192.0.2.11", email, "geheim123")).hasStatusOk();
    }

    private MvcTestResult loginFrom(String ip, String email, String password) {
        return mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, password))
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .exchange();
    }

    @Test
    void login_wrongPasswordAndUnknownEmail_giveTheSameAnswer() {
        String email = uniqueEmail();
        register(email, "richtig123");

        MvcTestResult wrongPassword = loginRequest(email, "falsch123");
        MvcTestResult unknownEmail = loginRequest(uniqueEmail(), "falsch123");

        for (MvcTestResult result : new MvcTestResult[] {wrongPassword, unknownEmail}) {
            assertThat(result)
                    .hasStatus(HttpStatus.UNAUTHORIZED)
                    .hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                    .bodyJson().extractingPath("$.detail").isEqualTo("E-Mail oder Passwort ist falsch.");
        }
    }

    @Test
    void login_returnsBearerToken() {
        String email = uniqueEmail();
        register(email, "geheim123");

        assertThat(loginRequest(email, "geheim123"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.tokenType", t -> assertThat(t).asString().isEqualTo("Bearer"))
                .hasPathSatisfying("$.expiresIn", e -> assertThat(e).asNumber().isEqualTo(3600))
                // Ein JWT besteht aus drei Base64-Teilen, getrennt durch Punkte
                .hasPathSatisfying("$.accessToken", t -> assertThat(t).asString().matches("[\\w-]+\\.[\\w-]+\\.[\\w-]+"));
    }

    // ------------------------------------------------------------------ Zugriffsschutz

    @Test
    void withoutToken_returns401AsProblemDetail() {
        assertThat(mvc.get().uri("/api/applications"))
                .hasStatus(HttpStatus.UNAUTHORIZED)
                .hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.title").isEqualTo("Nicht angemeldet");
    }

    @Test
    void withForgedToken_returns401() {
        // Das echte Token, aber die Signatur (letzter Teil) verändert: So sähe es aus,
        // wenn jemand im Payload z. B. seine Rolle auf ADMIN ändert.
        String forged = bearer.substring(0, bearer.length() - 4) + "AAAA";
        assertThat(mvc.get().uri("/api/applications").header(HttpHeaders.AUTHORIZATION, forged))
                .hasStatus(HttpStatus.UNAUTHORIZED);

        assertThat(mvc.get().uri("/api/applications").header(HttpHeaders.AUTHORIZATION, "Bearer kein.echtes.token"))
                .hasStatus(HttpStatus.UNAUTHORIZED);
    }

    // ------------------------------------------------------------------ Datentrennung

    /**
     * Das "Fertig, wenn" von Etappe 4: Zwei Nutzer arbeiten parallel und sehen
     * nichts voneinander. Jeder Zugriff auf fremde Daten ergibt 404, als gäbe es
     * sie nicht, auch Ändern und Löschen.
     */
    @Test
    void twoUsers_cannotSeeOrTouchEachOthersData() throws Exception {
        // Anna (der Nutzer aus @BeforeEach) legt Firma und Bewerbung an
        long annasCompany = idOf(send("POST", "/api/companies", """
                {"name": "Geheim GmbH"}
                """), HttpStatus.CREATED);
        long annasApplication = idOf(send("POST", "/api/applications", """
                {"position": "Annas Stelle", "companyId": %d}
                """.formatted(annasCompany)), HttpStatus.CREATED);
        String anna = bearer;

        // Ben meldet sich an
        String ben = registerAndLogin(uniqueEmail());
        bearer = ben;

        // Listen: leer
        assertThat(get("/api/companies")).hasStatusOk().bodyJson().extractingPath("$").asArray().isEmpty();
        assertThat(get("/api/applications")).hasStatusOk()
                .bodyJson().extractingPath("$.page.totalElements").isEqualTo(0);
        assertThat(get("/api/applications?companyId=" + annasCompany)).hasStatusOk()
                .bodyJson().extractingPath("$.page.totalElements").isEqualTo(0);

        // Einzelzugriffe: 404 statt 403, damit Ben nicht einmal erfährt, dass es die IDs gibt
        assertThat(get("/api/companies/" + annasCompany)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get("/api/companies/" + annasCompany + "/applications")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get("/api/applications/" + annasApplication)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(get("/api/applications/" + annasApplication + "/history")).hasStatus(HttpStatus.NOT_FOUND);

        // Ändern und Löschen: ebenfalls 404
        assertThat(send("PUT", "/api/companies/" + annasCompany, """
                {"name": "Gekapert"}
                """)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(changeStatus(annasApplication, "WITHDRAWN")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(delete("/api/applications/" + annasApplication)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(delete("/api/companies/" + annasCompany)).hasStatus(HttpStatus.NOT_FOUND);

        // Eine Bewerbung an Annas Firma hängen: 404 (Firma "gibt es nicht")
        assertThat(send("POST", "/api/applications", """
                {"position": "Trojaner", "companyId": %d}
                """.formatted(annasCompany))).hasStatus(HttpStatus.NOT_FOUND);

        // Eigene Bewerbung auf Annas Firma umhängen: ebenfalls 404
        long bensCompany = idOf(send("POST", "/api/companies", """
                {"name": "Geheim GmbH"}
                """), HttpStatus.CREATED);   // gleicher Name wie bei Anna: erlaubt, Namen sind pro Nutzer eindeutig
        long bensApplication = idOf(send("POST", "/api/applications", """
                {"position": "Bens Stelle", "companyId": %d}
                """.formatted(bensCompany)), HttpStatus.CREATED);
        assertThat(send("PUT", "/api/applications/" + bensApplication, """
                {"position": "Bens Stelle", "companyId": %d}
                """.formatted(annasCompany))).hasStatus(HttpStatus.NOT_FOUND);

        // Und bei Anna ist alles noch unverändert da
        bearer = anna;
        assertThat(get("/api/applications/" + annasApplication)).hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.status", s -> assertThat(s).asString().isEqualTo("WISHLIST"))
                .hasPathSatisfying("$.company.name", n -> assertThat(n).asString().isEqualTo("Geheim GmbH"));
        assertThat(get("/api/applications")).hasStatusOk()
                .bodyJson().extractingPath("$.page.totalElements").isEqualTo(1);
    }

    // ------------------------------------------------------------------ Admin

    @Test
    void adminEndpoint_401WithoutToken_403ForUsers_200ForAdmins() throws Exception {
        assertThat(mvc.get().uri("/api/admin/users")).hasStatus(HttpStatus.UNAUTHORIZED);

        // Normaler Nutzer: angemeldet, aber nicht berechtigt → 403 (nicht 404: Dass es
        // einen Admin-Bereich gibt, ist kein Geheimnis. Geheim sind nur fremde Daten.)
        assertThat(get("/api/admin/users"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .bodyJson().extractingPath("$.title").isEqualTo("Zugriff verweigert");

        // Admins kann man nicht über die API anlegen, darum direkt in die Datenbank
        String adminEmail = uniqueEmail();
        users.save(new UserAccount(adminEmail, passwordEncoder.encode("admin1234"), Role.ADMIN));
        String admin = login(adminEmail, "admin1234");

        assertThat(mvc.get().uri("/api/admin/users").header(HttpHeaders.AUTHORIZATION, admin))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$[*].email", emails -> assertThat(emails).asArray().contains(adminEmail))
                .hasPathSatisfying("$[*].role", roles -> assertThat(roles).asArray().contains("ADMIN", "USER"))
                .doesNotHavePath("$[0].passwordHash");
    }

    // ------------------------------------------------------------------ Actuator

    @Test
    void actuator_healthIsPublicButDetailsAndMetricsOnlyForAdmins() throws Exception {
        // Ohne Token: nur der Gesamtstatus, keine Einzelheiten
        assertThat(mvc.get().uri("/actuator/health")).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.status", s -> assertThat(s).asString().isEqualTo("UP"))
                .doesNotHavePath("$.components");
        assertThat(mvc.get().uri("/actuator/health/readiness")).hasStatusOk();
        assertThat(mvc.get().uri("/actuator/info")).hasStatusOk().bodyJson()
                .hasPathSatisfying("$.java.version", v -> assertThat(v).asString().startsWith("25"));

        assertThat(mvc.get().uri("/actuator/metrics")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(get("/actuator/metrics")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/actuator/prometheus")).hasStatus(HttpStatus.FORBIDDEN);

        String adminEmail = uniqueEmail();
        users.save(new UserAccount(adminEmail, passwordEncoder.encode("admin1234"), Role.ADMIN));
        String admin = login(adminEmail, "admin1234");

        assertThat(mvc.get().uri("/actuator/health").header(HttpHeaders.AUTHORIZATION, admin))
                .hasStatusOk().bodyJson()
                .hasPathSatisfying("$.components.db.status", s -> assertThat(s).asString().isEqualTo("UP"));
        assertThat(mvc.get().uri("/actuator/metrics/jvm.memory.used").header(HttpHeaders.AUTHORIZATION, admin))
                .hasStatusOk();
        MvcTestResult prometheus = mvc.get().uri("/actuator/prometheus")
                .header(HttpHeaders.AUTHORIZATION, admin).exchange();
        assertThat(prometheus).hasStatusOk();
        assertThat(prometheus.getResponse().getContentAsString()).contains("jvm_memory_used_bytes");
    }

    // ------------------------------------------------------------------ CORS

    @Test
    void cors_preflightFromAllowedOrigin_isAccepted() {
        // So fragt der Browser vor einem POST mit Token nach: ohne Token, mit OPTIONS
        MvcTestResult preflight = mvc.options().uri("/api/applications")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "authorization, content-type")
                .exchange();

        assertThat(preflight)
                .hasStatusOk()
                .hasHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173");
        assertThat(preflight.getResponse().getHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS))
                .containsIgnoringCase("authorization");
    }

    @Test
    void cors_actualRequest_exposesLocationHeader() {
        assertThat(mvc.post().uri("/api/companies")
                .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Cors GmbH"}
                        """))
                .hasStatus(HttpStatus.CREATED)
                .hasHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, "Location");
    }

    @Test
    void cors_preflightFromForeignOrigin_isRejected() {
        assertThat(mvc.options().uri("/api/applications")
                .header(HttpHeaders.ORIGIN, "https://boese.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .hasStatus(HttpStatus.FORBIDDEN)
                .doesNotContainHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN);
    }

    // ------------------------------------------------------------------ Doku

    @Test
    void openApiDocumentation_isPublicAndListsAllEndpoints() {
        assertThat(mvc.get().uri("/v3/api-docs"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.info.title", t -> assertThat(t).asString().isEqualTo("Job-Tracker API"))
                // "Authorize"-Knopf in Swagger UI: Bearer-Token als Standard für alle Endpunkte ...
                .hasPathSatisfying("$.components.securitySchemes.bearerAuth.scheme",
                        s -> assertThat(s).asString().isEqualTo("bearer"))
                .hasPathSatisfying("$.security[0].bearerAuth", s -> assertThat(s).asArray().isEmpty())
                // ... außer Login und Registrieren
                .hasPathSatisfying("$.paths['/api/auth/login'].post.security", s -> assertThat(s).asArray().isEmpty())
                .hasPathSatisfying("$.paths", paths -> assertThat(paths).asMap().containsOnlyKeys(
                        "/api/applications",
                        "/api/applications/{id}",
                        "/api/admin/users",
                        "/api/applications/{applicationId}/activities",
                        "/api/applications/{applicationId}/activities/{id}",
                        "/api/applications/{applicationId}/interviews",
                        "/api/applications/{applicationId}/interviews/{id}",
                        "/api/applications/{id}/history",
                        "/api/applications/{id}/status",
                        "/api/applications/{id}/status/undo",
                        "/api/auth/login",
                        "/api/auth/me",
                        "/api/auth/register",
                        "/api/companies",
                        "/api/companies/{id}",
                        "/api/companies/{companyId}/applications",
                        "/api/companies/{companyId}/contacts",
                        "/api/companies/{companyId}/contacts/{id}",
                        "/api/stats",
                        "/api/suggestions",
                        "/api/suggestions/{id}",
                        "/api/tags"));
    }

    @Test
    void swaggerUi_isReachableWithoutToken() {
        // /swagger-ui.html leitet auf die eigentliche Seite weiter
        assertThat(mvc.get().uri("/swagger-ui.html")).hasStatus3xxRedirection();
        assertThat(mvc.get().uri("/swagger-ui/index.html")).hasStatusOk();
    }

    // ------------------------------------------------------------------ Hilfsmethoden

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }

    private static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }

    private MvcTestResult register(String email, String password) {
        return mvc.post().uri("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, password)).exchange();
    }

    private MvcTestResult loginRequest(String email, String password) {
        return mvc.post().uri("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(credentials(email, password)).exchange();
    }

    /** Meldet an und liefert den fertigen Header-Wert "Bearer eyJ...". */
    private String login(String email, String password) {
        MvcTestResult result = loginRequest(email, password);
        assertThat(result).hasStatusOk();
        try {
            return "Bearer " + JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String registerAndLogin(String email) {
        assertThat(register(email, "geheim123")).hasStatus(HttpStatus.CREATED);
        return login(email, "geheim123");
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer).exchange();
    }

    private MvcTestResult delete(String uri) {
        return mvc.delete().uri(uri).header(HttpHeaders.AUTHORIZATION, bearer).exchange();
    }

    private MvcTestResult send(String method, String uri, String json) {
        var request = switch (method) {
            case "POST" -> mvc.post();
            case "PUT" -> mvc.put();
            case "PATCH" -> mvc.patch();
            default -> throw new IllegalArgumentException(method);
        };
        return request.uri(uri).header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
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
