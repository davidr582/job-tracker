package io.github.davidr582.jobtracker.stats;

import static io.github.davidr582.jobtracker.application.ApplicationStatus.APPLIED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.INTERVIEW;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.OFFER;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.REJECTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.SCREENING;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WISHLIST;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WITHDRAWN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Prüft die Statistik-Abfragen gegen echtes PostgreSQL. Die erwarteten Zahlen
 * sind von Hand aus diesem Datensatz berechnet:
 *
 * <pre>
 *  Anna   Quelle    Verlauf                                          abgeschickt  Antwort  Interview  Angebot
 *  A      LINKEDIN  02.11. APPLIED → 06.11. INTERVIEW → REJECTED     ja           4 Tage   ja         nein
 *  B      LINKEDIN  03.11. APPLIED                                   ja           nein     nein       nein
 *  C      REFERRAL  10.11. APPLIED → 20.11. SCREENING → ... OFFER    ja           10 Tage  ja         ja
 *  D      (keine)   direkt als APPLIED angelegt, 07.12.              ja           nein     nein       nein
 *  E      (keine)   WISHLIST                                         nein
 *  F      (keine)   WISHLIST → WITHDRAWN                             nein
 *  Ben    LINKEDIN  APPLIED → INTERVIEW (darf nirgends mitzählen)
 * </pre>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class StatsRepositoryTest {

    private static final List<String> RESPONSE = names(StatsService.RESPONSE_STATUSES);
    private static final List<String> INTERVIEWS = names(StatsService.INTERVIEW_STATUSES);
    private static final List<String> OFFERS = names(StatsService.OFFER_STATUSES);

    @Autowired
    private TestEntityManager em;

    @Autowired
    private StatsRepository repository;

    private Long anna;

    private static List<String> names(java.util.Set<ApplicationStatus> statuses) {
        return statuses.stream().map(Enum::name).toList();
    }

    /** Eine Uhr, die auf 9 Uhr UTC des angegebenen Tags steht. */
    private static Clock on(String date) {
        return Clock.fixed(Instant.parse(date + "T09:00:00Z"), ZoneOffset.UTC);
    }

    @BeforeEach
    void setUp() {
        anna = em.persist(new UserAccount("anna@example.com", "hash", Role.USER)).getId();
        Long ben = em.persist(new UserAccount("ben@example.com", "hash", Role.USER)).getId();
        Company acme = em.persist(new Company(anna, "ACME GmbH", null, null));
        Company bens = em.persist(new Company(ben, "Bens Firma", null, null));

        JobApplication a = application(acme, WISHLIST, null, ApplicationSource.LINKEDIN);
        a.changeStatus(APPLIED, on("2026-11-02"));
        a.changeStatus(INTERVIEW, on("2026-11-06"));
        a.changeStatus(REJECTED, on("2026-11-20"));

        JobApplication b = application(acme, WISHLIST, null, ApplicationSource.LINKEDIN);
        b.changeStatus(APPLIED, on("2026-11-03"));

        JobApplication c = application(acme, WISHLIST, null, ApplicationSource.REFERRAL);
        c.changeStatus(APPLIED, on("2026-11-10"));
        c.changeStatus(SCREENING, on("2026-11-20"));
        c.changeStatus(INTERVIEW, on("2026-11-25"));
        c.changeStatus(OFFER, on("2026-12-01"));

        application(acme, APPLIED, LocalDate.of(2026, 12, 7), null);                        // D
        application(acme, WISHLIST, null, null);                                            // E
        application(acme, WISHLIST, null, null).changeStatus(WITHDRAWN, on("2026-11-15")); // F

        JobApplication bensApplication = application(bens, WISHLIST, null, ApplicationSource.LINKEDIN);
        bensApplication.changeStatus(APPLIED, on("2026-11-02"));
        bensApplication.changeStatus(INTERVIEW, on("2026-11-03"));

        em.flush();
        em.clear();
    }

    /** Legt eine Bewerbung an. Statuswechsel danach landen beim flush() mit in der Datenbank. */
    private JobApplication application(Company company, ApplicationStatus status, LocalDate appliedOn,
                                       ApplicationSource source) {
        JobApplication application = new JobApplication("Dev", company, status, null, appliedOn, null);
        application.setSource(source);
        return em.persist(application);
    }

    @Test
    void countByStatus_jpqlConstructorExpression() {
        assertThat(repository.countByStatus(anna))
                .containsExactlyInAnyOrder(
                        new StatusCount(APPLIED, 2),     // B, D
                        new StatusCount(REJECTED, 1),    // A
                        new StatusCount(OFFER, 1),       // C
                        new StatusCount(WISHLIST, 1),    // E
                        new StatusCount(WITHDRAWN, 1));  // F
    }

    @Test
    void successBySource_usesCurrentStatusAndHistory() {
        assertThat(repository.successBySource(anna, RESPONSE, INTERVIEWS, OFFERS))
                .extracting(StatsRepository.SourceSuccess::getSource,
                        StatsRepository.SourceSuccess::getApplications,
                        StatsRepository.SourceSuccess::getResponses,
                        StatsRepository.SourceSuccess::getInterviews,
                        StatsRepository.SourceSuccess::getOffers)
                .containsExactly(
                        // A hatte ein Interview, obwohl der Status JETZT "REJECTED" ist: Das weiß nur die Historie
                        tuple("LINKEDIN", 2L, 1L, 1L, 0L),
                        tuple("REFERRAL", 1L, 1L, 1L, 1L),
                        // D: unbekannte Quelle. E und F wurden nie abgeschickt und fehlen
                        tuple(null, 1L, 0L, 0L, 0L));
    }

    @Test
    void responseTime_averagesDaysUntilFirstResponse() {
        StatsRepository.ResponseTime responseTime = repository.responseTime(anna, RESPONSE);

        // A: 02.11. → 06.11. = 4 Tage, C: 10.11. → 20.11. = 10 Tage; (4 + 10) / 2 = 7
        assertThat(responseTime.getAverageDays()).isEqualTo(7.0);
        assertThat(responseTime.getSamples()).isEqualTo(2);
    }

    @Test
    void responseTime_withoutResponses_isNull() {
        Long nobody = em.persist(new UserAccount("niemand@example.com", "hash", Role.USER)).getId();

        StatsRepository.ResponseTime responseTime = repository.responseTime(nobody, RESPONSE);

        assertThat(responseTime.getAverageDays()).isNull();
        assertThat(responseTime.getSamples()).isZero();
    }

    @Test
    void countPerWeek_groupsByMonday() {
        assertThat(repository.countPerWeek(anna, LocalDate.of(2026, 11, 1)))
                .extracting(StatsRepository.WeekCount::getWeekStart, StatsRepository.WeekCount::getCount)
                .containsExactly(
                        tuple(LocalDate.of(2026, 11, 2), 2L),   // A (Mo 02.11.) und B (Di 03.11.)
                        tuple(LocalDate.of(2026, 11, 9), 1L),   // C (Di 10.11.)
                        tuple(LocalDate.of(2026, 12, 7), 1L));  // D (Mo 07.12.)
    }

    @Test
    void countPerWeek_respectsStartDate() {
        assertThat(repository.countPerWeek(anna, LocalDate.of(2026, 11, 9)))
                .extracting(StatsRepository.WeekCount::getWeekStart)
                .containsExactly(LocalDate.of(2026, 11, 9), LocalDate.of(2026, 12, 7));
    }
}
