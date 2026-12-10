package io.github.davidr582.jobtracker.suggestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import io.github.davidr582.jobtracker.FixedClockTestConfig;
import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.interview.InterviewService;
import io.github.davidr582.jobtracker.interview.InterviewType;
import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.security.AppUserDetailsService;
import io.github.davidr582.jobtracker.suggestion.SuggestionService.AcceptResult;
import io.github.davidr582.jobtracker.suggestion.SuggestionService.PendingSuggestion;
import io.github.davidr582.jobtracker.suggestion.dto.SuggestionRequest;
import io.github.davidr582.jobtracker.token.ApiTokenScope;
import io.github.davidr582.jobtracker.token.ApiTokenService;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.EnumSet;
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
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Vorschläge aus Mails: einreichen über die API (wie ein Agent es tut), zuordnen,
 * übernehmen, verwerfen und die Seite "Aus Mails".
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, FixedClockTestConfig.class})
class SuggestionIntegrationTest {

    /** Die Mail kam gestern an; "heute" ist der 10.12.2026 (FixedClockTestConfig). */
    private static final OffsetDateTime RECEIVED = OffsetDateTime.parse("2026-12-09T14:30:00+01:00");

    @Autowired
    MockMvcTester mvc;
    @Autowired
    SuggestionService suggestions;
    @Autowired
    ApiTokenService tokens;
    @Autowired
    CompanyService companies;
    @Autowired
    JobApplicationService applications;
    @Autowired
    InterviewService interviews;
    @Autowired
    UserAccountRepository users;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    AppUserDetailsService userDetailsService;

    private AppUser me;

    @BeforeEach
    void setUp() {
        me = newUser();
    }

    // ------------------------------------------------------------------ API

    @Test
    void agentSubmitsWithToken_secondSubmitOfSameMailChangesNothing() {
        String token = tokens.create(me.id(), "Agent", EnumSet.of(ApiTokenScope.SUGGESTIONS_WRITE), 30).plainText();
        String json = """
                {"externalId": "mail-123", "receivedAt": "2026-12-09T14:30:00+01:00",
                 "companyName": "Nordlicht Software", "position": "Junior Java Developer",
                 "status": "REJECTED", "subject": "Ihre Bewerbung",
                 "mailUrl": "https://mail.google.com/mail/u/0/#all/mail-123"}
                """;

        MvcTestResult first = submit(token, json);
        assertThat(first).hasStatus(HttpStatus.CREATED);
        assertThat(first.getResponse().getHeader(HttpHeaders.LOCATION)).contains("/api/suggestions/");
        assertThat(first).bodyJson().extractingPath("$.state").isEqualTo("PENDING");

        MvcTestResult again = submit(token, json.replace("REJECTED", "OFFER"));
        assertThat(again).hasStatusOk();
        // Der alte Vorschlag bleibt unverändert, auch wenn der Agent diesmal etwas anderes meint
        assertThat(again).bodyJson().extractingPath("$.status").isEqualTo("REJECTED");
        assertThat(suggestions.countPending(me.id())).isEqualTo(1);

        // Mit diesem Token darf der Agent nur einreichen, nicht lesen
        assertThat(mvc.get().uri("/api/suggestions").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus(HttpStatus.FORBIDDEN);
    }

    @Test
    void submit_validatesInput() {
        String token = tokens.create(me.id(), "Agent", EnumSet.of(ApiTokenScope.SUGGESTIONS_WRITE), 30).plainText();

        assertThat(submit(token, """
                {"externalId": "x", "status": "REJECTED"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);   // Firma fehlt
        assertThat(submit(token, """
                {"externalId": "x", "companyName": "A", "status": "REJECTED", "mailUrl": "javascript:alert(1)"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);   // kein http(s)-Link
        assertThat(submit(token, """
                {"externalId": "x", "companyName": "A", "status": "VIELLEICHT"}
                """)).hasStatus(HttpStatus.BAD_REQUEST);   // unbekannter Status
    }

    @Test
    void passwordLogin_canListAndRead_andOnlySeesOwnSuggestions() {
        Long id = submit(me, "mail-a", "Firma A", null, ApplicationStatus.REJECTED).suggestion().id();
        AppUser other = newUser();
        // Gleiche Mail-ID bei einem anderen Nutzer: ein eigener Vorschlag, kein Konflikt
        submit(other, "mail-a", "Firma B", null, ApplicationStatus.REJECTED);

        assertThat(mvc.get().uri("/api/suggestions").with(jwtFor(me))).hasStatusOk()
                .bodyJson().extractingPath("$[*].companyName").asArray().containsExactly("Firma A");
        assertThat(mvc.get().uri("/api/suggestions/" + id).with(jwtFor(me))).hasStatusOk();
        assertThat(mvc.get().uri("/api/suggestions/" + id).with(jwtFor(other))).hasStatus(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------------------------ Zuordnen

    @Test
    void pending_suggestsTheMatchingApplication() {
        ApplicationResponse nordlicht = application(me, "Nordlicht Software GmbH", "Junior Java Developer",
                ApplicationStatus.APPLIED);
        ApplicationResponse other = application(me, "Ganz Andere AG", "Tester", ApplicationStatus.APPLIED);
        submit(me, "m1", "nordlicht software", "Junior Java Developer", ApplicationStatus.INTERVIEW);
        submit(me, "m2", "Unbekannt KG", "Dev", ApplicationStatus.APPLIED);

        List<PendingSuggestion> pending = suggestions.pending(me.id());
        assertThat(pending).hasSize(2);

        PendingSuggestion match = pending.getFirst();
        assertThat(match.defaultTarget()).isEqualTo(nordlicht.id());
        assertThat(match.matches()).extracting(SuggestionService.Candidate::applicationId).containsExactly(nordlicht.id());
        assertThat(match.others()).extracting(SuggestionService.Candidate::applicationId).containsExactly(other.id());

        PendingSuggestion noMatch = pending.get(1);
        assertThat(noMatch.defaultTarget()).isNull();   // "Neue Bewerbung anlegen"
        assertThat(noMatch.matches()).isEmpty();
    }

    @Test
    void companyNameMatcher_ignoresLegalFormsCaseAndAccents() {
        assertThat(CompanyNameMatcher.normalize("Müller & Söhne GmbH & Co. KG")).isEqualTo("muller sohne");
        assertThat(CompanyNameMatcher.score("Bergwerk Digital AG", "bergwerk digital")).isEqualTo(2);
        assertThat(CompanyNameMatcher.score("Bergwerk", "Bergwerk Digital AG")).isEqualTo(1);
        assertThat(CompanyNameMatcher.score("Werk", "Bergwerk Digital")).isZero();   // nur ganze Wörter
        assertThat(CompanyNameMatcher.score("AG", "Bergwerk AG")).isZero();          // nur Rechtsform
        assertThat(CompanyNameMatcher.score("IT", "IT Solutions")).isZero();         // zu kurz
        assertThat(CompanyNameMatcher.score(null, "X")).isZero();
    }

    @Test
    void pending_suggestsNewApplication_forASecondPositionAtTheSameCompany() {
        // Echter Fall: Absage zu einer Stelle, später Eingangsbestätigung zu einer anderen
        ApplicationResponse saab = application(me, "Saab Germany", "Software Test Engineer",
                ApplicationStatus.REJECTED);
        submit(me, "m1", "Saab", "DevSecOps Engineer (m/w/d)", ApplicationStatus.APPLIED);
        submit(me, "m2", "Saab", "Software Test Engineer (m/w/d)", ApplicationStatus.REJECTED);

        List<PendingSuggestion> pending = suggestions.pending(me.id());

        PendingSuggestion secondPosition = pending.getFirst();
        assertThat(secondPosition.defaultTarget()).isNull();   // "Neue Bewerbung anlegen"
        // Die Saab-Bewerbung bleibt trotzdem als Auswahl oben in der Liste
        assertThat(secondPosition.matches()).extracting(SuggestionService.Candidate::applicationId)
                .containsExactly(saab.id());

        PendingSuggestion samePosition = pending.get(1);   // "(m/w/d)" zählt nicht
        assertThat(samePosition.defaultTarget()).isEqualTo(saab.id());
    }

    @Test
    void defaultTarget_keepsTheMatch_whenOnlyThePositionWordingDiffers() {
        MailSuggestion rejection = new MailSuggestion(me.id(),
                request("m1", "Saab", "Testingenieur", ApplicationStatus.REJECTED, null));
        SuggestionService.Candidate applied = new SuggestionService.Candidate(7L, "Software Test Engineer", "Saab",
                ApplicationStatus.APPLIED, true);
        // Eine Absage passt zur offenen Bewerbung, auch wenn die Mail die Stelle anders nennt
        assertThat(SuggestionService.defaultTarget(rejection, List.of(applied))).isEqualTo(7L);
        assertThat(SuggestionService.defaultTarget(rejection, List.of())).isNull();

        assertThat(SuggestionService.normalizePosition("  DevSecOps  Engineer (m/w/d) ")).isEqualTo("devsecops engineer");
        assertThat(SuggestionService.normalizePosition("(m/w/d)")).isNull();
        assertThat(SuggestionService.positionScore("Java Developer (w/m/d)", "java developer")).isEqualTo(5);
        assertThat(SuggestionService.positionScore("Junior Java Developer", "Java Developer")).isEqualTo(3);
        assertThat(SuggestionService.positionScore(null, "Java Developer")).isZero();
    }

    // ------------------------------------------------------------------ Übernehmen / Verwerfen

    @Test
    void acceptIntoExisting_changesStatusWithTheMailsDate() {
        ApplicationResponse app = application(me, "Nordlicht", "Dev", ApplicationStatus.APPLIED);
        Long id = submit(me, "m1", "Nordlicht", "Dev", ApplicationStatus.REJECTED).suggestion().id();

        AcceptResult result = suggestions.accept(me.id(), id, app.id(), null);

        assertThat(result.created()).isFalse();
        assertThat(result.skippedFrom()).isNull();
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.REJECTED);
        // Historie mit dem Zeitpunkt der Mail, nicht dem des Klicks
        assertThat(applications.history(me.id(), app.id()).getLast().changedAt()).isEqualTo(RECEIVED.toInstant());
        assertThat(suggestions.findById(me.id(), id).state()).isEqualTo(SuggestionState.ACCEPTED);
        assertThat(suggestions.findById(me.id(), id).applicationId()).isEqualTo(app.id());

        // Ein zweiter Klick (z. B. aus einem alten Tab) wird abgelehnt
        assertThatThrownBy(() -> suggestions.accept(me.id(), id, app.id(), null)).isInstanceOf(ConflictException.class);
    }

    @Test
    void acceptIntoExisting_withForbiddenTransition_keepsStatusButAddsInterview() {
        ApplicationResponse app = application(me, "Nordlicht", "Dev", ApplicationStatus.REJECTED);
        Long id = suggestions.submit(me.id(), request("m1", "Nordlicht", "Dev", ApplicationStatus.INTERVIEW,
                OffsetDateTime.parse("2026-12-15T10:00:00+01:00"))).suggestion().id();

        AcceptResult result = suggestions.accept(me.id(), id, app.id(), null);

        assertThat(result.skippedFrom()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.REJECTED);
        assertThat(interviews.findAll(me.id(), app.id())).hasSize(1);
    }

    @Test
    void acceptAsNew_reusesCompanyByName_andAddsInterviewOnlyOnce() {
        Long companyId = companies.create(me.id(), new CompanyRequest("Bergwerk Digital AG", null, null, null)).id();
        OffsetDateTime interviewAt = OffsetDateTime.parse("2026-12-15T10:00:00+01:00");
        Long id = suggestions.submit(me.id(), request("m1", "bergwerk digital ag", "Java Dev",
                ApplicationStatus.INTERVIEW, interviewAt)).suggestion().id();

        AcceptResult result = suggestions.accept(me.id(), id, null, "  Java Developer  ");

        assertThat(result.created()).isTrue();
        ApplicationResponse created = applications.findById(me.id(), result.applicationId());
        assertThat(created.position()).isEqualTo("Java Developer");      // vom Nutzer überschrieben
        assertThat(created.company().id()).isEqualTo(companyId);        // keine zweite Firma
        assertThat(created.status()).isEqualTo(ApplicationStatus.INTERVIEW);
        assertThat(created.appliedOn()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(created.tags()).containsExactly(SuggestionService.MAIL_TAG);
        assertThat(created.notes()).startsWith("Aus Mail: Betreff m1");
        assertThat(interviews.findAll(me.id(), created.id())).singleElement().satisfies(iv -> {
            assertThat(iv.scheduledAt()).isEqualTo(interviewAt.toInstant());
            assertThat(iv.type()).isEqualTo(InterviewType.VIDEO);
        });

        // Eine zweite Mail zum selben Termin legt kein zweites Interview an
        Long reminder = suggestions.submit(me.id(), request("m2", "Bergwerk Digital AG", "Java Dev",
                ApplicationStatus.INTERVIEW, interviewAt)).suggestion().id();
        suggestions.accept(me.id(), reminder, created.id(), null);
        assertThat(interviews.findAll(me.id(), created.id())).hasSize(1);
    }

    @Test
    void acceptAsNew_withoutPosition_isRejected_andNewCompanyIsCreated() {
        Long id = submit(me, "m1", "Neue Firma GmbH", null, ApplicationStatus.APPLIED).suggestion().id();
        assertThatThrownBy(() -> suggestions.accept(me.id(), id, null, " "))
                .isInstanceOf(BadRequestException.class);

        AcceptResult result = suggestions.accept(me.id(), id, null, "Backend Dev");
        assertThat(applications.findById(me.id(), result.applicationId()).company().name()).isEqualTo("Neue Firma GmbH");
    }

    @Test
    void dismiss_and_foreignSuggestions() {
        Long id = submit(me, "m1", "Spam AG", null, ApplicationStatus.OFFER).suggestion().id();
        AppUser other = newUser();

        assertThatThrownBy(() -> suggestions.dismiss(other.id(), id)).isInstanceOf(ResourceNotFoundException.class);
        suggestions.dismiss(me.id(), id);

        assertThat(suggestions.pending(me.id())).isEmpty();
        assertThat(suggestions.recentlyHandled(me.id())).extracting(MailSuggestion::getState)
                .containsExactly(SuggestionState.DISMISSED);
        assertThatThrownBy(() -> suggestions.dismiss(me.id(), id)).isInstanceOf(ConflictException.class);
    }

    // ------------------------------------------------------------------ Webseite

    @Test
    void webPage_showsBadgeAndSuggestion_acceptWithOneClick() {
        ApplicationResponse app = application(me, "Nordlicht", "Dev", ApplicationStatus.APPLIED);
        Long id = submit(me, "m1", "Nordlicht", "Dev", ApplicationStatus.REJECTED).suggestion().id();

        assertThat(mvc.get().uri("/board").with(user(me))).hasStatusOk().bodyText()
                .contains("class=\"badge\"", "1 offene Vorschläge");
        assertThat(mvc.get().uri("/suggestions").with(user(me))).hasStatusOk().bodyText()
                .contains("Nordlicht", "Absage", "Betreff m1", "Neue Bewerbung anlegen");

        MvcTestResult accepted = mvc.post().uri("/suggestions/" + id + "/accept").with(user(me)).with(csrf())
                .param("target", String.valueOf(app.id())).exchange();
        assertThat(accepted).hasStatus3xxRedirection().hasRedirectedUrl("/suggestions");
        assertThat(accepted.getMvcResult().getFlashMap().get("success")).asString().contains("Absage");
        assertThat(applications.findById(me.id(), app.id()).status()).isEqualTo(ApplicationStatus.REJECTED);

        assertThat(mvc.get().uri("/suggestions").with(user(me))).hasStatusOk().bodyText()
                .contains("Keine offenen Vorschläge", "Zuletzt erledigt", "/applications/" + app.id())
                .doesNotContain("class=\"badge\"");
    }

    @Test
    void webPage_newApplicationDismissAndErrors() {
        Long newOne = submit(me, "m1", "Neu GmbH", "Dev", ApplicationStatus.APPLIED).suggestion().id();
        Long spam = submit(me, "m2", "Spam AG", null, ApplicationStatus.OFFER).suggestion().id();

        assertThat(mvc.post().uri("/suggestions/" + newOne + "/accept").with(user(me)).with(csrf())
                .param("target", "new").param("position", "Dev")).hasStatus3xxRedirection();
        assertThat(suggestions.findById(me.id(), newOne).applicationId()).isNotNull();

        MvcTestResult missingPosition = mvc.post().uri("/suggestions/" + spam + "/accept").with(user(me))
                .with(csrf()).param("target", "new").exchange();
        assertThat(missingPosition.getMvcResult().getFlashMap().get("error")).asString().contains("Position");
        MvcTestResult invalidTarget = mvc.post().uri("/suggestions/" + spam + "/accept").with(user(me))
                .with(csrf()).param("target", "abc").exchange();
        assertThat(invalidTarget.getMvcResult().getFlashMap().get("error")).asString().contains("Ungültige Auswahl");

        assertThat(mvc.post().uri("/suggestions/" + spam + "/dismiss").with(user(me)).with(csrf()))
                .hasStatus3xxRedirection();
        assertThat(suggestions.findById(me.id(), spam).state()).isEqualTo(SuggestionState.DISMISSED);
        MvcTestResult twice = mvc.post().uri("/suggestions/" + spam + "/dismiss").with(user(me)).with(csrf()).exchange();
        assertThat(twice.getMvcResult().getFlashMap().get("error")).asString().contains("schon bearbeitet");

        assertThat(mvc.post().uri("/suggestions/" + spam + "/dismiss").with(user(newUser())).with(csrf()))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    // ------------------------------------------------------------------ Hilfsmethoden

    private MvcTestResult submit(String token, String json) {
        return mvc.post().uri("/api/suggestions").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private SuggestionService.SubmitResult submit(AppUser owner, String mailId, String company, String position,
                                                  ApplicationStatus status) {
        return suggestions.submit(owner.id(), request(mailId, company, position, status, null));
    }

    private static SuggestionRequest request(String mailId, String company, String position, ApplicationStatus status,
                                             OffsetDateTime interviewAt) {
        return new SuggestionRequest(mailId, RECEIVED, "Betreff " + mailId, null, company, position, status, null,
                interviewAt, interviewAt == null ? null : InterviewType.VIDEO, null, null, "Zusammenfassung");
    }

    private ApplicationResponse application(AppUser owner, String company, String position, ApplicationStatus status) {
        Long companyId = companies.create(owner.id(), new CompanyRequest(company, null, null, null)).id();
        return applications.create(owner.id(), new CreateApplicationRequest(
                position, companyId, status, null, null, null, null, Set.of()));
    }

    /** Wie nach einem Login per Passwort: JWT mit Rolle USER. */
    private static RequestPostProcessor jwtFor(AppUser user) {
        return jwt().jwt(token -> token.subject(String.valueOf(user.id())))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private AppUser newUser() {
        String email = "mail-" + UUID.randomUUID() + "@example.com";
        users.save(new UserAccount(email, passwordEncoder.encode("geheim123"), Role.USER));
        return (AppUser) userDetailsService.loadUserByUsername(email);
    }
}
