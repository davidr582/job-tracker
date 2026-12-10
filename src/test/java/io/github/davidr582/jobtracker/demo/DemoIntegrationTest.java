package io.github.davidr582.jobtracker.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import io.github.davidr582.jobtracker.FixedClockTestConfig;
import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.application.ApplicationFilter;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.stats.StatsService;
import io.github.davidr582.jobtracker.suggestion.SuggestionService;
import io.github.davidr582.jobtracker.suggestion.SuggestionService.PendingSuggestion;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Das Demo-Konto, eingeschaltet über {@code jobtracker.demo.enabled=true}.
 *
 * <p>Andere Einstellungen als die übrigen Tests bedeuten: Spring startet hierfür einen
 * eigenen Anwendungskontext (etwas langsamer, aber sauber getrennt). Die feste Uhr
 * (10.12.2026) macht die "vor X Tagen"-Daten vorhersagbar.
 */
@SpringBootTest(properties = "jobtracker.demo.enabled=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, FixedClockTestConfig.class})
class DemoIntegrationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    @Autowired
    MockMvcTester mvc;
    @Autowired
    DemoDataService demoData;
    @Autowired
    UserAccountRepository users;
    @Autowired
    CompanyService companies;
    @Autowired
    JobApplicationService applications;
    @Autowired
    StatsService stats;
    @Autowired
    SuggestionService suggestions;

    @Test
    void startup_fillsDemoAccountWithDatesRelativeToToday() {
        // Beim Start der App schon passiert (DemoReset.onStartup), hier nur zur Sicherheit erneut
        demoData.reset();
        Long demoId = demoUserId();

        List<ApplicationResponse> apps = allApplications(demoId);
        assertThat(apps).hasSize(12);
        assertThat(companies.findAll(demoId)).hasSize(7);
        assertThat(apps).extracting(ApplicationResponse::status)
                .contains(ApplicationStatus.WISHLIST, ApplicationStatus.APPLIED, ApplicationStatus.INTERVIEW,
                        ApplicationStatus.OFFER, ApplicationStatus.REJECTED, ApplicationStatus.WITHDRAWN);

        ApplicationResponse offer = apps.stream().filter(a -> a.status() == ApplicationStatus.OFFER).findFirst().orElseThrow();
        assertThat(offer.appliedOn()).isEqualTo(TODAY.minusDays(55));
        assertThat(applications.history(demoId, offer.id())).hasSize(4);   // Merkliste→Beworben→Vorauswahl→Interview→Angebot

        var numbers = stats.stats(demoId, 12);
        assertThat(numbers.sentApplications()).isEqualTo(10);
        assertThat(numbers.averageDaysToFirstResponse()).isNotNull();

        // Drei Vorschläge "aus Mails": die Einladung passt zur Bergwerk-Bewerbung, die
        // Eingangsbestätigung gehört zu einer Firma, die es noch nicht gibt
        List<PendingSuggestion> pending = suggestions.pending(demoId);
        assertThat(pending).hasSize(3);
        PendingSuggestion invitation = pending.stream()
                .filter(p -> p.suggestion().getStatus() == ApplicationStatus.INTERVIEW).findFirst().orElseThrow();
        assertThat(invitation.matches().getFirst().position()).isEqualTo("Softwareentwickler Java");
        assertThat(invitation.defaultTarget()).isEqualTo(invitation.matches().getFirst().applicationId());
        assertThat(pending).filteredOn(p -> p.defaultTarget() == null).hasSize(1);
    }

    @Test
    void reset_removesWhatVisitorsChanged() {
        Long demoId = demoUserId();
        companies.create(demoId, new CompanyRequest("Von einem Besucher", null, null, null));

        demoData.reset();

        assertThat(companies.findAll(demoId)).hasSize(7)
                .extracting(c -> c.name()).doesNotContain("Von einem Besucher");
        assertThat(users.findAll()).filteredOn(u -> u.getEmail().equals(demoData.email())).hasSize(1);
    }

    @Test
    void demoButton_logsInWithOneClick() {
        assertThat(mvc.get().uri("/login")).hasStatusOk().bodyText().contains("Demo ausprobieren");

        MvcTestResult login = mvc.post().uri("/demo").with(csrf()).exchange();
        assertThat(login).hasStatus3xxRedirection().hasRedirectedUrl("/board");

        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        assertThat(mvc.get().uri("/board").session(session)).hasStatusOk().bodyText()
                .contains("Junior Java Developer", "Rheinblick");
    }

    @Test
    void demoButton_needsCsrfToken() {
        assertThat(mvc.post().uri("/demo")).hasStatus(HttpStatus.FORBIDDEN);
    }

    private Long demoUserId() {
        return users.findByEmail(demoData.email()).orElseThrow().getId();
    }

    private List<ApplicationResponse> allApplications(Long ownerId) {
        return applications.findAll(ownerId, new ApplicationFilter(null, null, null, null), Pageable.unpaged()).getContent();
    }
}
