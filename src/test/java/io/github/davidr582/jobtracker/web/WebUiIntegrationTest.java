package io.github.davidr582.jobtracker.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import io.github.davidr582.jobtracker.FixedClockTestConfig;
import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.security.AppUserDetailsService;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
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

    private AppUser me;

    @BeforeEach
    void setUp() {
        me = newUser();
    }

    // ------------------------------------------------------------------ Anmeldung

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
        Long companyId = companies.create(owner.id(),
                new CompanyRequest("Firma " + UUID.randomUUID(), null, null, null)).id();
        return applications.create(owner.id(), new CreateApplicationRequest(
                position, companyId, status, null, null, null, null, Set.of()));
    }
}
