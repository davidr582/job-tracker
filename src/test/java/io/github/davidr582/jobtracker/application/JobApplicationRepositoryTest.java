package io.github.davidr582.jobtracker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.context.ActiveProfiles;

/**
 * Repository-Tests: nur die JPA-Schicht, aber gegen ein echtes PostgreSQL.
 *
 * <ul>
 *   <li>{@code @DataJpaTest} startet JPA, Flyway und die Repositories. Jeder Test
 *       läuft in einer Transaktion, die am Ende zurückgerollt wird. So beginnt
 *       jeder Test mit einer leeren Datenbank.</li>
 *   <li>{@code @AutoConfigureTestDatabase(replace = NONE)}: Spring soll die
 *       Datenbank NICHT durch eine eingebettete ersetzen, sondern unseren
 *       Container verwenden.</li>
 *   <li>{@link TestEntityManager} legt Testdaten direkt an, am Repository vorbei.</li>
 * </ul>
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class JobApplicationRepositoryTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private JobApplicationRepository repository;

    private Long anna;
    private Long ben;
    private Company acme;
    private Company zeta;

    @BeforeEach
    void setUp() {
        // Zwei Nutzer. Die Tests arbeiten als Anna, Ben hat eine eigene Bewerbung,
        // die in keinem von Annas Ergebnissen auftauchen darf.
        anna = em.persist(new UserAccount("anna@example.com", "hash", Role.USER)).getId();
        ben = em.persist(new UserAccount("ben@example.com", "hash", Role.USER)).getId();
        acme = em.persist(new Company(anna, "ACME GmbH", null, null));
        zeta = em.persist(new Company(anna, "Zeta AG", null, null));
        Company bensCompany = em.persist(new Company(ben, "ACME GmbH", null, null));
        persist("Dev 1", acme, ApplicationStatus.APPLIED, LocalDate.of(2026, 11, 1)).replaceTags(List.of("remote", "java"));
        persist("Dev 2", acme, ApplicationStatus.INTERVIEW, LocalDate.of(2026, 11, 15)).setSource(ApplicationSource.LINKEDIN);
        persist("Dev 3", zeta, ApplicationStatus.APPLIED, LocalDate.of(2026, 11, 30)).replaceTags(List.of("remote"));
        persist("Dev 4", zeta, ApplicationStatus.WISHLIST, null);
        persist("Fremd", bensCompany, ApplicationStatus.APPLIED, LocalDate.of(2026, 11, 1)).replaceTags(List.of("remote"));
        // flush: alles in die Datenbank schreiben. clear: den Cache von Hibernate leeren,
        // damit die Tests wirklich aus der Datenbank lesen und nicht aus dem Speicher.
        em.flush();
        em.clear();
    }

    private JobApplication persist(String position, Company company, ApplicationStatus status, LocalDate appliedOn) {
        return em.persist(new JobApplication(position, company, status, null, appliedOn, null));
    }

    private List<String> positions(ApplicationFilter filter) {
        return repository.findAll(annas(filter), Sort.by("position")).stream()
                .map(JobApplication::getPosition)
                .toList();
    }

    /** So kombiniert auch der Service: immer erst auf den Besitzer einschränken. */
    private Specification<JobApplication> annas(ApplicationFilter filter) {
        return JobApplicationSpecifications.ownedBy(anna).and(JobApplicationSpecifications.matching(filter));
    }

    @Test
    void ownedBy_withoutFilter_returnsOnlyOwnApplications() {
        assertThat(positions(new ApplicationFilter(null, null, null, null)))
                .containsExactly("Dev 1", "Dev 2", "Dev 3", "Dev 4");
    }

    @Test
    void filter_byStatus() {
        assertThat(positions(new ApplicationFilter(ApplicationStatus.APPLIED, null, null, null)))
                .containsExactly("Dev 1", "Dev 3");
    }

    @Test
    void filter_byCompany() {
        assertThat(positions(ApplicationFilter.forCompany(zeta.getId())))
                .containsExactly("Dev 3", "Dev 4");
    }

    @Test
    void filter_byDateRange_includesBothBoundaries() {
        assertThat(positions(new ApplicationFilter(null, null, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 15))))
                .containsExactly("Dev 1", "Dev 2");
    }

    @Test
    void filter_byDateRange_excludesApplicationsWithoutDate() {
        assertThat(positions(new ApplicationFilter(null, null, LocalDate.of(2000, 1, 1), null)))
                .doesNotContain("Dev 4");
    }

    @Test
    void filter_combined_allConditionsMustMatch() {
        assertThat(positions(new ApplicationFilter(ApplicationStatus.APPLIED, acme.getId(), null, null)))
                .containsExactly("Dev 1");
    }

    @Test
    void findAll_withPaging_returnsPageAndTotals() {
        Page<JobApplication> page = repository.findAll(
                annas(new ApplicationFilter(null, null, null, null)),
                PageRequest.of(1, 3, Sort.by("position")));

        assertThat(page.getContent()).extracting(JobApplication::getPosition).containsExactly("Dev 4");
        assertThat(page.getTotalElements()).isEqualTo(4);
        assertThat(page.getTotalPages()).isEqualTo(2);
    }

    @Test
    void findAll_sortByCompanyName() {
        Page<JobApplication> page = repository.findAll(
                annas(new ApplicationFilter(null, null, null, null)),
                PageRequest.of(0, 10, Sort.by(Sort.Order.desc("company.name"), Sort.Order.asc("position"))));

        assertThat(page.getContent()).extracting(JobApplication::getPosition)
                .containsExactly("Dev 3", "Dev 4", "Dev 1", "Dev 2");
    }

    /**
     * Prüft das @EntityGraph: Die Firma muss schon geladen sein, ohne dass eine
     * weitere Abfrage nötig ist. Hibernate.isInitialized() ist false, solange eine
     * LAZY-Beziehung nur ein Platzhalter ("Proxy") ist.
     */
    @Test
    void findAll_loadsCompanyEagerlyViaEntityGraph() {
        Page<JobApplication> page = repository.findAll(
                annas(new ApplicationFilter(null, null, null, null)),
                PageRequest.of(0, 10));

        assertThat(page.getContent()).allSatisfy(application ->
                assertThat(Hibernate.isInitialized(application.getCompany())).isTrue());
    }

    @Test
    void findById_loadsCompanyEagerlyViaEntityGraph() {
        Long id = repository.findAll(annas(new ApplicationFilter(null, null, null, null))).getFirst().getId();
        em.clear();

        JobApplication application = repository.findByIdAndOwnerId(id, anna).orElseThrow();

        assertThat(Hibernate.isInitialized(application.getCompany())).isTrue();
    }

    @Test
    void findByIdAndOwnerId_foreignApplication_isEmpty() {
        Long annasId = repository.findAll(annas(new ApplicationFilter(null, null, null, null))).getFirst().getId();

        assertThat(repository.findByIdAndOwnerId(annasId, ben)).isEmpty();
    }

    @Test
    void statusChanges_areSavedWithApplication_andLoadedInOrder() {
        JobApplication application = repository.saveAndFlush(
                new JobApplication("Historie", acme, ApplicationStatus.WISHLIST, null, null, null));
        Clock monday = Clock.fixed(Instant.parse("2026-12-07T09:00:00Z"), ZoneOffset.UTC);
        application.changeStatus(ApplicationStatus.APPLIED, monday);
        application.changeStatus(ApplicationStatus.INTERVIEW, Clock.offset(monday, Duration.ofDays(3)));
        em.flush();
        em.clear();

        JobApplication reloaded = repository.findByIdAndOwnerId(application.getId(), anna).orElseThrow();

        assertThat(reloaded.getStatusChanges())
                .extracting(StatusChange::getToStatus, StatusChange::getChangedAt)
                .containsExactly(
                        tuple(ApplicationStatus.APPLIED, Instant.parse("2026-12-07T09:00:00Z")),
                        tuple(ApplicationStatus.INTERVIEW, Instant.parse("2026-12-10T09:00:00Z")));
    }

    @Test
    void deletingApplication_deletesItsHistory() {
        JobApplication application = repository.saveAndFlush(
                new JobApplication("Weg damit", acme, ApplicationStatus.WISHLIST, null, null, null));
        application.changeStatus(ApplicationStatus.APPLIED, Clock.systemUTC());
        em.flush();

        repository.delete(application);
        em.flush();

        Long remaining = em.getEntityManager()
                .createQuery("select count(s) from StatusChange s", Long.class)
                .getSingleResult();
        assertThat(remaining).isZero();
    }

    @Test
    void filter_byTag_ignoresCase() {
        assertThat(positions(new ApplicationFilter(null, null, null, null, null, " REMOTE ")))
                .containsExactly("Dev 1", "Dev 3");
    }

    @Test
    void filter_bySource() {
        assertThat(positions(new ApplicationFilter(null, null, null, null, ApplicationSource.LINKEDIN, null)))
                .containsExactly("Dev 2");
    }

    @Test
    void countTagsByOwner_countsOnlyOwnTags_mostUsedFirst() {
        assertThat(repository.countTagsByOwner(anna))
                .extracting(TagUsage::getName, TagUsage::getCount)
                .containsExactly(tuple("remote", 2L), tuple("java", 1L));
    }

    /**
     * Der N+1-Test: Eine Seite mit 4 Bewerbungen samt Firmen UND Tags darf nur
     * 2 SQL-Befehle kosten: einen für Bewerbungen + Firmen (JOIN über @EntityGraph)
     * und einen für die Tags aller 4 Bewerbungen (@BatchSize). Ohne BatchSize
     * wären es 1 + 4 = 5, bei 20 Bewerbungen pro Seite 21.
     */
    @Test
    void pageWithCompaniesAndTags_needsOnlyTwoQueries() {
        Statistics statistics = em.getEntityManager().getEntityManagerFactory()
                .unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        Page<JobApplication> page = repository.findAll(
                annas(new ApplicationFilter(null, null, null, null)), PageRequest.of(0, 10));
        page.forEach(application -> {
            application.getCompany().getName();
            application.getTags();
        });

        assertThat(page.getContent()).hasSize(4);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(2);
    }

    @Test
    void auditFields_areSetOnInsert() {
        JobApplication saved = repository.saveAndFlush(
                new JobApplication("Neu", acme, ApplicationStatus.WISHLIST, null, null, null));

        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
    }
}
