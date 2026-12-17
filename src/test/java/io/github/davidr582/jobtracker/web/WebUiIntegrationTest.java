package io.github.davidr582.jobtracker.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import io.github.davidr582.jobtracker.FixedClockTestConfig;
import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.activity.ActivityService;
import io.github.davidr582.jobtracker.activity.ActivityType;
import io.github.davidr582.jobtracker.activity.dto.ActivityRequest;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.contact.ContactService;
import io.github.davidr582.jobtracker.interview.InterviewService;
import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.security.AppUserDetailsService;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Die Weboberfläche im Zusammenspiel: Login per Formular, Sessions, CSRF-Schutz,
 * Seiten und htmx-Fragmente, gegen ein echtes PostgreSQL.
 *
 * <p>Dieselbe Konfiguration wie {@code JobTrackerIntegrationTest}: Dann verwendet Spring
 * den schon gestarteten Anwendungskontext wieder, statt einen zweiten zu starten.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, FixedClockTestConfig.class})
class WebUiIntegrationTest {

    @Autowired
    MockMvcTester mvc;
    @Autowired
    UserAccountRepository users;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    AppUserDetailsService userDetailsService;
    @Autowired
    CompanyService companies;
    @Autowired
    JobApplicationService applications;
    @Autowired
    InterviewService interviews;
    @Autowired
    ContactService contacts;
    @Autowired
    ActivityService activities;

    private AppUser me;

    @BeforeEach
    void setUp() {
        me = newUser();
    }

    // ------------------------------------------------------------------ Anmeldung

    @Test
    void loginPage_withoutDemo_hasNoDemoButton() {
        // Im Profil "test" ist das Demo-Konto aus (siehe DemoIntegrationTest für "an")
        assertThat(mvc.get().uri("/login")).hasStatusOk().bodyText().doesNotContain("Demo ausprobieren");
        assertThat(mvc.post().uri("/demo").with(csrf())).hasStatus4xxClientError();   // den Endpunkt gibt es dann nicht
    }

    @Test
    void protectedPage_redirectsToLogin_loginPageIsPublic() {
        assertThat(mvc.get().uri("/board")).hasStatus3xxRedirection().redirectedUrl().endsWith("/login");
        assertThat(mvc.get().uri("/login")).hasStatusOk().bodyText().contains("Anmelden");
        // Statische Dateien braucht auch die Login-Seite
        assertThat(mvc.get().uri("/webjars/htmx.org/dist/htmx.min.js")).hasStatusOk();
        assertThat(mvc.get().uri("/webjars/picocss__pico/css/pico.min.css")).hasStatusOk();
    }

    @Test
    void register_thenLoginWithForm() {
        String email = "web-" + UUID.randomUUID() + "@example.com";

        assertThat(mvc.post().uri("/register").with(csrf())
                .param("email", email).param("password", "geheim123"))
                .hasStatus3xxRedirection().hasRedirectedUrl("/login?registered");

        assertThat(mvc.perform(formLogin("/login").userParameter("email").user(email).password("geheim123")))
                .hasStatus3xxRedirection().hasRedirectedUrl("/board");
        assertThat(mvc.perform(formLogin("/login").userParameter("email").user(email).password("falsch123")))
                .hasStatus3xxRedirection().hasRedirectedUrl("/login?error");
    }

    @Test
    void formLogin_afterFiveWrongPasswords_isLockedBeforeThePasswordIsChecked() {
        String ip = "192.0.2.20";   // eigene IP, damit andere Tests nicht mitzählen
        for (int i = 0; i < 4; i++) {
            assertThat(formLoginFrom(ip, me.email(), "falsch123"))
                    .hasStatus3xxRedirection().hasRedirectedUrl("/login?error");
        }
        // Der 5. Fehlversuch sperrt und sagt es gleich
        assertThat(formLoginFrom(ip, me.email(), "falsch123"))
                .hasStatus3xxRedirection().hasRedirectedUrl("/login?locked=15");

        // Jetzt hilft auch das richtige Passwort nicht, und es entsteht keine Anmeldung
        MvcTestResult locked = formLoginFrom(ip, me.email(), "geheim123");
        assertThat(locked).hasStatus3xxRedirection().hasRedirectedUrl("/login?locked=15");
        assertThat(locked.getRequest().getSession(false)).isNull();

        assertThat(mvc.get().uri("/login?locked=15")).hasStatusOk().bodyText()
                .contains("Zu viele Fehlversuche", "für 15 Minuten gesperrt");
        // Von einer anderen IP klappt es
        assertThat(formLoginFrom("192.0.2.21", me.email(), "geheim123"))
                .hasStatus3xxRedirection().hasRedirectedUrl("/board");
    }

    private MvcTestResult formLoginFrom(String ip, String email, String password) {
        return mvc.post().uri("/login").with(csrf())
                .param("email", email).param("password", password)
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .exchange();
    }

    @Test
    void register_showsValidationErrorsAndDuplicateEmail() {
        assertThat(mvc.post().uri("/register").with(csrf()).param("email", "kaputt").param("password", "kurz"))
                .hasStatusOk().bodyText().contains("aria-invalid=\"true\"");

        assertThat(mvc.post().uri("/register").with(csrf()).param("email", me.email()).param("password", "geheim123"))
                .hasStatusOk().bodyText().contains("gibt es schon ein Konto");
    }

    @Test
    void formWithoutCsrfToken_isRejected() {
        assertThat(mvc.post().uri("/register").param("email", "x@example.com").param("password", "geheim123"))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void webPages_sendContentSecurityPolicy() {
        MvcTestResult result = mvc.get().uri("/login").exchange();
        assertThat(result.getResponse().getHeader("Content-Security-Policy")).contains("default-src 'self'");
    }

    @Test
    void api_staysStatelessAndAnswersWithJson() {
        // Kein Redirect auf die Login-Seite und keine Session: Die API-Kette gilt weiter
        MvcTestResult result = mvc.get().uri("/api/applications").exchange();
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED).hasContentType("application/problem+json");
        assertThat(result.getResponse().getHeader(HttpHeaders.SET_COOKIE)).isNull();
    }

    // ------------------------------------------------------------------ Board

    @Test
    void board_showsOnlyOwnApplicationsInTheirColumn() {
        ApplicationResponse mine = createApplication(me, "Java-Entwickler", ApplicationStatus.APPLIED);
        createApplication(newUser(), "Fremde Stelle", ApplicationStatus.APPLIED);

        assertThat(mvc.get().uri("/board").with(as(me))).hasStatusOk().bodyText()
                .contains("Java-Entwickler", "card-" + mine.id(), "Beworben")
                .doesNotContain("Fremde Stelle");
    }

    @Test
    void board_statusChangeViaHtmx_returnsOnlyTheBoardFragment() {
        ApplicationResponse app = createApplication(me, "Backend", ApplicationStatus.APPLIED);

        MvcTestResult result = mvc.post().uri("/board/applications/{id}/status", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true")
                .param("status", "INTERVIEW").param("version", app.version().toString())
                .exchange();

        assertThat(result).hasStatusOk().bodyText()
                .startsWith("<div id=\"board\"")   // nur das Fragment, keine ganze Seite
                .doesNotContain("<html");
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    @Test
    void board_forbiddenTransition_showsMessageInsteadOfError() {
        ApplicationResponse app = createApplication(me, "Frontend", ApplicationStatus.APPLIED);

        assertThat(mvc.post().uri("/board/applications/{id}/status", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true").param("status", "WISHLIST"))
                .hasStatusOk().bodyText().contains("nicht erlaubt");
    }

    @Test
    void board_afterAMove_offersUndo_whichPutsTheCardBack() {
        ApplicationResponse app = createApplication(me, "Verklickt", ApplicationStatus.APPLIED);

        MvcTestResult moved = mvc.post().uri("/board/applications/{id}/status", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true").param("status", "REJECTED").exchange();
        long newVersion = applications.findById(me.id(), app.id()).version();
        assertThat(moved).hasStatusOk().bodyText()
                .contains("Absage", "Rückgängig", "/board/applications/" + app.id() + "/status/undo")
                .contains("name=\"version\" value=\"" + newVersion + "\"");

        MvcTestResult undone = mvc.post().uri("/board/applications/{id}/status/undo", app.id()).with(as(me))
                .with(csrf()).header("HX-Request", "true").param("version", Long.toString(newVersion)).exchange();
        assertThat(undone).hasStatusOk().bodyText()
                .startsWith("<div id=\"board\"")
                .contains("Zurückgenommen", "Verklickt")
                .doesNotContain("Rückgängig</button>");
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(applications.history(me.id(), app.id())).isEmpty();
    }

    @Test
    void board_undoWithOutdatedVersion_changesNothing() {
        ApplicationResponse app = createApplication(me, "Zweimal geändert", ApplicationStatus.APPLIED);
        ApplicationResponse first = applications.changeStatus(me.id(), app.id(), ApplicationStatus.SCREENING, null);
        applications.changeStatus(me.id(), app.id(), ApplicationStatus.INTERVIEW, null);   // z. B. in einem anderen Tab

        assertThat(mvc.post().uri("/board/applications/{id}/status/undo", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true").param("version", first.version().toString()))
                .hasStatusOk().bodyText().contains("notice error");
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.INTERVIEW);
    }

    @Test
    void board_undoWithoutJavaScript_redirectsAndShowsTheNotice() {
        ApplicationResponse app = createApplication(me, "Ohne JS", ApplicationStatus.APPLIED);
        applications.changeStatus(me.id(), app.id(), ApplicationStatus.INTERVIEW, null);

        MvcTestResult result = mvc.post().uri("/board/applications/{id}/status/undo", app.id()).with(as(me))
                .with(csrf()).exchange();

        assertThat(result).hasStatus3xxRedirection().hasRedirectedUrl("/board")
                .flash().containsKey("moved");
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void board_cardsCarryWhatDragAndDropNeeds() throws Exception {
        ApplicationResponse open = createApplication(me, "Offen", ApplicationStatus.WISHLIST);
        ApplicationResponse done = createApplication(me, "Fertig", ApplicationStatus.REJECTED);

        String html = mvc.get().uri("/board").with(as(me)).exchange().getResponse().getContentAsString();

        assertThat(html)
                .contains("data-drop-status=\"INTERVIEW\"", "data-drop-status=\"ACCEPTED\"")
                .contains("data-move-url=\"/board/applications/" + open.id() + "/status\"")
                .contains("data-allowed=\"APPLIED WITHDRAWN\"");
        // Eine abgeschlossene Karte ist nicht ziehbar
        String doneCard = html.substring(html.indexOf("id=\"card-" + done.id() + "\""));
        assertThat(doneCard.substring(0, doneCard.indexOf('>'))).doesNotContain("draggable", "data-move-url");
    }

    @Test
    void detail_undoButton_takesBackTheLastChange() {
        ApplicationResponse app = createApplication(me, "Detail", ApplicationStatus.APPLIED);
        ApplicationResponse moved = applications.changeStatus(me.id(), app.id(), ApplicationStatus.OFFER, null);
        assertThat(mvc.get().uri("/applications/{id}", app.id()).with(as(me))).bodyText()
                .contains("Letzten Wechsel rückgängig");

        assertThat(mvc.post().uri("/applications/{id}/status/undo", app.id()).with(as(me)).with(csrf())
                .param("version", moved.version().toString()))
                .hasStatus3xxRedirection().hasRedirectedUrl("/applications/" + app.id());
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.APPLIED);

        // Ohne Historie gibt es nichts zurückzunehmen: kein Knopf, und ein POST zeigt einen Hinweis
        assertThat(mvc.get().uri("/applications/{id}", app.id()).with(as(me))).bodyText()
                .doesNotContain("Letzten Wechsel rückgängig");
        assertThat(mvc.post().uri("/applications/{id}/status/undo", app.id()).with(as(me)).with(csrf()))
                .hasStatus3xxRedirection().flash().containsKey("error");
    }

    @Test
    void board_andDetail_flagApplicationsWithoutActivityForFourWeeks() throws Exception {
        // Feste Uhr in den Tests: heute ist der 10.12.2026
        ApplicationResponse quiet = createApplication(me, "Still", ApplicationStatus.APPLIED, LocalDate.of(2026, 11, 1));
        ApplicationResponse recent = createApplication(me, "Frisch", ApplicationStatus.APPLIED, LocalDate.of(2026, 11, 20));
        ApplicationResponse moved = createApplication(me, "Bewegt", ApplicationStatus.APPLIED, LocalDate.of(2026, 10, 1));
        applications.changeStatus(me.id(), moved.id(), ApplicationStatus.INTERVIEW, null);   // heute
        ApplicationResponse done = createApplication(me, "Erledigt", ApplicationStatus.REJECTED, LocalDate.of(2026, 9, 1));
        ApplicationResponse wish = createApplication(me, "Merken", ApplicationStatus.WISHLIST, LocalDate.of(2026, 9, 1));

        String html = mvc.get().uri("/board").with(as(me)).exchange().getResponse().getContentAsString();

        assertThat(cardOf(html, quiet.id())).contains("Nachfassen? Seit 39 Tagen still");
        for (ApplicationResponse notOverdue : List.of(recent, moved, done, wish)) {
            assertThat(cardOf(html, notOverdue.id())).as(notOverdue.position()).doesNotContain("Nachfassen");
        }
        assertThat(mvc.get().uri("/applications/{id}", quiet.id()).with(as(me))).bodyText()
                .contains("Seit 39 Tagen hat sich bei dieser Bewerbung nichts getan");
        assertThat(mvc.get().uri("/applications/{id}", recent.id()).with(as(me))).bodyText()
                .doesNotContain("Nachfassen");
    }

    // ------------------------------------------------------------------ Aktivitäten

    @Test
    void activity_addViaHtmx_showsIt_andClearsTheFollowUpHintOutOfBand() throws Exception {
        ApplicationResponse app = createApplication(me, "Still", ApplicationStatus.APPLIED, LocalDate.of(2026, 11, 1));
        assertThat(mvc.get().uri("/applications/{id}", app.id()).with(as(me))).bodyText()
                .contains("Nachfassen?", "Aktivitäten", "Noch nichts eingetragen");

        MvcTestResult result = mvc.post().uri("/applications/{id}/activities", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true")
                .param("occurredOn", "2026-12-09").param("type", "CALL").param("text", "Recruiterin angerufen")
                .exchange();

        assertThat(result).hasStatusOk().bodyText()
                .startsWith("<section id=\"activities\"")
                .contains("Recruiterin angerufen", "09.12.2026", "Anruf")
                // Der Hinweis oben wird "out of band" mit ersetzt, jetzt leer
                .contains("id=\"follow-up\" hx-swap-oob=\"true\"")
                .doesNotContain("Nachfassen?");
        String board = mvc.get().uri("/board").with(as(me)).exchange().getResponse().getContentAsString();
        assertThat(cardOf(board, app.id())).doesNotContain("Nachfassen");
    }

    @Test
    void activity_noteIsNoContact_soTheHintStays() {
        ApplicationResponse app = createApplication(me, "Notiz", ApplicationStatus.APPLIED, LocalDate.of(2026, 11, 1));

        assertThat(mvc.post().uri("/applications/{id}/activities", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true")
                .param("occurredOn", "2026-12-09").param("type", "NOTE").param("text", "Gehalt recherchiert"))
                .hasStatusOk().bodyText().contains("Gehalt recherchiert", "Nachfassen? Seit 39 Tagen");
    }

    @Test
    void activity_invalidInput_keepsTheFormOpenWithErrors_withAndWithoutJavaScript() {
        ApplicationResponse app = createApplication(me, "Fehler", ApplicationStatus.APPLIED);

        assertThat(mvc.post().uri("/applications/{id}/activities", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true")
                .param("occurredOn", "2026-12-09").param("type", "CALL").param("text", "  "))
                .hasStatusOk().bodyText()
                .contains("<details open", "aria-invalid=\"true\"")
                .doesNotContain("<html");
        assertThat(mvc.post().uri("/applications/{id}/activities", app.id()).with(as(me)).with(csrf())
                .param("occurredOn", "2099-01-01").param("type", "CALL").param("text", "Zukunft"))
                .hasStatusOk().bodyText()
                .contains("<html", "<details open", "Zukunft");   // ganze Seite, Eingabe bleibt stehen
        assertThat(activities.findAll(me.id(), app.id())).isEmpty();
    }

    @Test
    void activity_deleteViaHtmx_andWithoutJavaScript() {
        ApplicationResponse app = createApplication(me, "Löschen", ApplicationStatus.APPLIED);
        Long first = activities.create(me.id(), app.id(),
                new ActivityRequest(LocalDate.of(2026, 12, 1), ActivityType.EMAIL, "Unterlagen geschickt")).id();
        Long second = activities.create(me.id(), app.id(),
                new ActivityRequest(LocalDate.of(2026, 12, 2), ActivityType.NOTE, "Notiz")).id();

        assertThat(mvc.post().uri("/applications/{a}/activities/{x}/delete", app.id(), first).with(as(me))
                .with(csrf()).header("HX-Request", "true"))
                .hasStatusOk().bodyText().doesNotContain("Unterlagen geschickt").contains("Notiz");
        assertThat(mvc.post().uri("/applications/{a}/activities/{x}/delete", app.id(), second).with(as(me))
                .with(csrf()))
                .hasStatus3xxRedirection().hasRedirectedUrl("/applications/" + app.id());
        assertThat(activities.findAll(me.id(), app.id())).isEmpty();
    }

    /** Das HTML einer Karte, von ihrem Anfang bis zum Ende des article-Elements. */
    private static String cardOf(String html, Long id) {
        String rest = html.substring(html.indexOf("id=\"card-" + id + "\""));
        return rest.substring(0, rest.indexOf("</article>"));
    }

    @Test
    void board_withoutJavaScript_redirectsBackToTheBoard() {
        ApplicationResponse app = createApplication(me, "Fullstack", ApplicationStatus.WISHLIST);

        assertThat(mvc.post().uri("/board/applications/{id}/status", app.id()).with(as(me)).with(csrf())
                .param("status", "APPLIED"))
                .hasStatus3xxRedirection().hasRedirectedUrl("/board");
    }

    @Test
    void board_foreignApplication_givesHtmlNotFoundPage() {
        ApplicationResponse foreign = createApplication(newUser(), "Fremd", ApplicationStatus.APPLIED);

        assertThat(mvc.post().uri("/board/applications/{id}/status", foreign.id()).with(as(me)).with(csrf())
                .param("status", "INTERVIEW"))
                .hasStatus(HttpStatus.NOT_FOUND).bodyText().contains("Nicht gefunden");
    }

    // ------------------------------------------------------------------ Bewerbungen

    @Test
    void createApplication_withNewCompany_redirectsToDetailPage() {
        MvcTestResult result = mvc.post().uri("/applications").with(as(me)).with(csrf())
                .param("position", "Java Developer")
                .param("newCompanyName", "Neue Firma " + UUID.randomUUID())
                .param("status", "APPLIED")
                .param("source", "LINKEDIN")
                .param("tags", "Java, remote, ,java")
                .exchange();

        assertThat(result).hasStatus3xxRedirection();
        String location = result.getResponse().getRedirectedUrl();
        assertThat(location).matches("/applications/\\d+");
        assertThat(mvc.get().uri(location).with(as(me))).hasStatusOk().bodyText()
                .contains("Java Developer", "LinkedIn", "remote", "Beworben");
    }

    @Test
    void createApplication_invalidInput_showsErrorsAndCreatesNoCompany() {
        String companyName = "Darf nicht entstehen " + UUID.randomUUID();
        assertThat(mvc.post().uri("/applications").with(as(me)).with(csrf())
                .param("position", "")
                .param("newCompanyName", companyName)
                .param("jobUrl", "kein link")
                .param("appliedOn", "2099-01-01"))
                .hasStatusOk().bodyText()
                .contains("aria-invalid=\"true\"", "kein link");
        // Die neue Firma wird erst nach erfolgreicher Prüfung angelegt
        assertThat(companies.findAll(me.id())).extracting(c -> c.name()).doesNotContain(companyName);
    }

    @Test
    void createApplication_withoutAnyCompany_showsCompanyError() {
        assertThat(mvc.post().uri("/applications").with(as(me)).with(csrf()).param("position", "Dev"))
                .hasStatusOk().bodyText().contains("Neue Bewerbung", "aria-invalid=\"true\"");
    }

    @Test
    void editApplication_staleVersion_showsConflictMessage() {
        ApplicationResponse app = createApplication(me, "Alt", ApplicationStatus.APPLIED);

        assertThat(mvc.post().uri("/applications/{id}", app.id()).with(as(me)).with(csrf())
                .param("position", "Neu").param("companyId", app.company().id().toString())
                .param("version", "-1"))
                .hasStatusOk().bodyText().contains("inzwischen geändert");

        assertThat(mvc.post().uri("/applications/{id}", app.id()).with(as(me)).with(csrf())
                .param("position", "Neu").param("companyId", app.company().id().toString())
                .param("version", app.version().toString()))
                .hasStatus3xxRedirection().hasRedirectedUrl("/applications/" + app.id());
        assertThat(applications.findById(me.id(), app.id()).position()).isEqualTo("Neu");
    }

    @Test
    void detailPage_escapesHtmlInNotes_andHidesForeignApplications() {
        Long companyId = companies.create(me.id(), new CompanyRequest("XSS GmbH " + UUID.randomUUID(), null, null, null)).id();
        ApplicationResponse app = applications.create(me.id(), new CreateApplicationRequest(
                "Pos", companyId, null, null, null, null, "<script>alert(1)</script>", Set.of()));

        assertThat(mvc.get().uri("/applications/{id}", app.id()).with(as(me))).hasStatusOk().bodyText()
                .contains("&lt;script&gt;alert(1)&lt;/script&gt;")
                .doesNotContain("<script>alert(1)</script>");
        assertThat(mvc.get().uri("/applications/{id}", app.id()).with(as(newUser())))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void detailPage_statusChangeAndDelete() {
        ApplicationResponse app = createApplication(me, "Löschkandidat", ApplicationStatus.APPLIED);

        assertThat(mvc.post().uri("/applications/{id}/status", app.id()).with(as(me)).with(csrf())
                .param("status", "INTERVIEW"))
                .hasStatus3xxRedirection().hasRedirectedUrl("/applications/" + app.id());
        assertThat(mvc.get().uri("/applications/{id}", app.id()).with(as(me))).bodyText()
                .contains("Beworben", "Interview");   // Verlauf: Beworben -> Interview

        assertThat(mvc.post().uri("/applications/{id}/delete", app.id()).with(as(me)).with(csrf()))
                .hasStatus3xxRedirection().hasRedirectedUrl("/board");
        assertThat(mvc.get().uri("/applications/{id}", app.id()).with(as(me))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void interviews_addViaHtmx_validate_andDelete() throws Exception {
        ApplicationResponse app = createApplication(me, "Mit Interview", ApplicationStatus.INTERVIEW);

        // ohne Termin: Fehler im Fragment, Formular bleibt aufgeklappt
        assertThat(mvc.post().uri("/applications/{id}/interviews", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true").param("type", "VIDEO"))
                .hasStatusOk().bodyText().startsWith("<section id=\"interviews\"").contains("open");

        // 15.12.2026 10:00 deutsche Zeit (Winterzeit, UTC+1)
        assertThat(mvc.post().uri("/applications/{id}/interviews", app.id()).with(as(me)).with(csrf())
                .header("HX-Request", "true")
                .param("scheduledAt", "2026-12-15T10:00").param("type", "ON_SITE").param("location", "Leipzig"))
                .hasStatusOk().bodyText().contains("15.12.2026, 10:00 Uhr", "Vor Ort", "Leipzig");

        var interview = interviews.findAll(me.id(), app.id()).getFirst();
        assertThat(interview.scheduledAt()).isEqualTo(java.time.Instant.parse("2026-12-15T09:00:00Z"));

        assertThat(mvc.post().uri("/applications/{a}/interviews/{i}/delete", app.id(), interview.id())
                .with(as(me)).with(csrf()).header("HX-Request", "true"))
                .hasStatusOk().bodyText().contains("Noch keine Interviews");
    }

    @Test
    void interviews_withoutJavaScript_redirectOrShowFullPage() {
        ApplicationResponse app = createApplication(me, "Ohne JS", ApplicationStatus.INTERVIEW);

        assertThat(mvc.post().uri("/applications/{id}/interviews", app.id()).with(as(me)).with(csrf())
                .param("scheduledAt", "2026-12-15T10:00").param("type", "PHONE"))
                .hasStatus3xxRedirection().hasRedirectedUrl("/applications/" + app.id());
        assertThat(mvc.post().uri("/applications/{id}/interviews", app.id()).with(as(me)).with(csrf())
                .param("type", "PHONE"))
                .hasStatusOk().bodyText().contains("<html", "aria-invalid=\"true\"");
    }

    // ------------------------------------------------------------------ Firmen

    @Test
    void companies_createListEditAndDelete() {
        String name = "Acme " + UUID.randomUUID();
        MvcTestResult created = mvc.post().uri("/companies").with(as(me)).with(csrf())
                .param("name", "  " + name + "  ").param("website", "").param("location", "Leipzig").exchange();
        assertThat(created).hasStatus3xxRedirection();
        String location = created.getResponse().getRedirectedUrl();
        assertThat(location).matches("/companies/\\d+");
        Long id = Long.valueOf(location.substring(location.lastIndexOf('/') + 1));

        var company = companies.findById(me.id(), id);
        assertThat(company.name()).isEqualTo(name);     // Leerzeichen am Rand entfernt
        assertThat(company.website()).isNull();          // leeres Feld -> null, kein Fehler

        assertThat(mvc.get().uri("/companies").with(as(me))).hasStatusOk().bodyText().contains(name, "Leipzig");
        assertThat(mvc.get().uri("/companies").with(as(newUser()))).hasStatusOk().bodyText().doesNotContain(name);

        assertThat(mvc.post().uri("/companies/{id}", id).with(as(me)).with(csrf())
                .param("name", name + " neu").param("version", company.version().toString()))
                .hasStatus3xxRedirection().hasRedirectedUrl("/companies/" + id);
        assertThat(mvc.get().uri("/companies/{id}", id).with(as(me))).hasStatusOk().bodyText().contains(name + " neu");

        assertThat(mvc.post().uri("/companies/{id}/delete", id).with(as(me)).with(csrf()))
                .hasStatus3xxRedirection().hasRedirectedUrl("/companies");
        assertThat(mvc.get().uri("/companies/{id}", id).with(as(me))).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void companies_validationDuplicateNameAndStaleVersion() {
        var existing = companies.create(me.id(), new CompanyRequest("Doppelt " + UUID.randomUUID(), null, null, null));

        assertThat(mvc.post().uri("/companies").with(as(me)).with(csrf())
                .param("name", "").param("website", "keine url"))
                .hasStatusOk().bodyText().contains("Neue Firma", "aria-invalid=\"true\"", "keine url");
        assertThat(mvc.post().uri("/companies").with(as(me)).with(csrf())
                .param("name", existing.name().toUpperCase()))
                .hasStatusOk().bodyText().contains("existiert bereits");
        assertThat(mvc.post().uri("/companies/{id}", existing.id()).with(as(me)).with(csrf())
                .param("name", "Egal").param("version", "-1"))
                .hasStatusOk().bodyText().contains("inzwischen geändert");
    }

    @Test
    void companies_withApplications_cannotBeDeleted_andForeignCompaniesAreHidden() {
        ApplicationResponse app = createApplication(me, "Hängt an der Firma", ApplicationStatus.APPLIED);
        Long companyId = app.company().id();

        assertThat(mvc.post().uri("/companies/{id}/delete", companyId).with(as(me)).with(csrf()))
                .hasStatus3xxRedirection().hasRedirectedUrl("/companies/" + companyId)
                .flash().containsKey("error");
        assertThat(mvc.get().uri("/companies/{id}", companyId).with(as(me))).hasStatusOk().bodyText()
                .contains("Hängt an der Firma");

        AppUser stranger = newUser();
        assertThat(mvc.get().uri("/companies/{id}", companyId).with(as(stranger))).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.post().uri("/companies/{id}/delete", companyId).with(as(stranger)).with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void contacts_addValidateAndDelete() {
        Long companyId = companies.create(me.id(), new CompanyRequest("Kontakt AG " + UUID.randomUUID(), null, null, null)).id();

        assertThat(mvc.post().uri("/companies/{id}/contacts", companyId).with(as(me)).with(csrf())
                .param("name", "").param("email", "keine-mail").param("phone", "abc"))
                .hasStatusOk().bodyText().contains("<html", "aria-invalid=\"true\"", "open");

        assertThat(mvc.post().uri("/companies/{id}/contacts", companyId).with(as(me)).with(csrf())
                .param("name", "Erika Muster").param("role", "Recruiterin").param("email", "erika@example.com")
                .param("phone", "+49 341 123456"))
                .hasStatus3xxRedirection().hasRedirectedUrl("/companies/" + companyId + "#contacts");
        assertThat(mvc.get().uri("/companies/{id}", companyId).with(as(me))).bodyText()
                .contains("Erika Muster", "Recruiterin", "mailto:erika@example.com");

        var contact = contacts.findAll(me.id(), companyId).getFirst();
        assertThat(mvc.post().uri("/companies/{c}/contacts/{k}/delete", companyId, contact.id())
                .with(as(me)).with(csrf()))
                .hasStatus3xxRedirection();
        assertThat(contacts.findAll(me.id(), companyId)).isEmpty();
    }

    // ------------------------------------------------------------------ Statistik

    @Test
    void stats_withoutApplications_showsHint() {
        assertThat(mvc.get().uri("/stats").with(as(me))).hasStatusOk().bodyText()
                .contains("Noch keine Bewerbungen")
                .doesNotContain("data-chart");
    }

    @Test
    void stats_showsTilesAndChartDataForOwnApplicationsOnly() throws Exception {
        createApplication(me, "Eins", ApplicationStatus.APPLIED);
        createApplication(me, "Zwei", ApplicationStatus.INTERVIEW);
        createApplication(newUser(), "Fremd", ApplicationStatus.OFFER);

        String body = mvc.get().uri("/stats").with(as(me)).exchange().getResponse().getContentAsString();

        assertThat(body).contains("Bewerbungen gesamt", "Erfolg nach Quelle", "chart.umd.min.js", "Ohne Angabe");
        // JSON im Attribut ist HTML-maskiert ("), nicht als rohes " (sonst endete das Attribut)
        assertThat(body).contains("data-chart=\"{&quot;labels&quot;:[&quot;Merkliste&quot;")
                .contains("{&quot;label&quot;:&quot;Bewerbungen&quot;,&quot;values&quot;:[0,1,0,1,0,0,0,0]}");
        assertThat(mvc.get().uri("/webjars/chart.js/dist/chart.umd.min.js")).hasStatusOk();
        assertThat(mvc.get().uri("/js/stats.js")).hasStatusOk();
    }

    // ------------------------------------------------------------------ Hilfsmethoden

    private AppUser newUser() {
        String email = "web-" + UUID.randomUUID() + "@example.com";
        users.save(new UserAccount(email, passwordEncoder.encode("geheim123"), Role.USER));
        return (AppUser) userDetailsService.loadUserByUsername(email);
    }

    /** Anfrage als dieser Nutzer, wie nach einem Login per Formular. */
    private static RequestPostProcessor as(AppUser user) {
        return user(user);
    }

    private ApplicationResponse createApplication(AppUser owner, String position, ApplicationStatus status) {
        return createApplication(owner, position, status, null);
    }

    private ApplicationResponse createApplication(AppUser owner, String position, ApplicationStatus status,
                                                  LocalDate appliedOn) {
        Long companyId = companies.create(owner.id(),
                new CompanyRequest("Firma " + UUID.randomUUID(), null, null, null)).id();
        return applications.create(owner.id(), new CreateApplicationRequest(
                position, companyId, status, null, null, appliedOn, null, Set.of()));
    }
}
