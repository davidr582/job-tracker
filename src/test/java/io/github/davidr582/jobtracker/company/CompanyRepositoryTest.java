package io.github.davidr582.jobtracker.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
class CompanyRepositoryTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private CompanyRepository repository;

    @Test
    void existsByNameIgnoreCase_ignoresUpperAndLowerCase() {
        em.persist(new Company("ACME GmbH", null, null));

        assertThat(repository.existsByNameIgnoreCase("acme gmbh")).isTrue();
        assertThat(repository.existsByNameIgnoreCase("ACME AG")).isFalse();
    }

    @Test
    void existsByNameIgnoreCaseAndIdNot_ignoresTheCompanyItself() {
        Company acme = em.persist(new Company("ACME GmbH", null, null));
        Company other = em.persist(new Company("Other", null, null));

        assertThat(repository.existsByNameIgnoreCaseAndIdNot("ACME GmbH", acme.getId())).isFalse();
        assertThat(repository.existsByNameIgnoreCaseAndIdNot("ACME GmbH", other.getId())).isTrue();
    }

    @Test
    void findAllByOrderByNameAsc_sortsAlphabetically() {
        em.persist(new Company("Zeta", null, null));
        em.persist(new Company("Alpha", null, null));
        em.persist(new Company("Mitte", null, null));

        assertThat(repository.findAllByOrderByNameAsc()).extracting(Company::getName)
                .containsExactly("Alpha", "Mitte", "Zeta");
    }

    @Test
    void hasApplications_detectsLinkedApplications() {
        Company withApplication = em.persist(new Company("Mit", null, null));
        Company without = em.persist(new Company("Ohne", null, null));
        em.persist(new JobApplication("Dev", withApplication, ApplicationStatus.APPLIED, null, null, null));

        assertThat(repository.hasApplications(withApplication.getId())).isTrue();
        assertThat(repository.hasApplications(without.getId())).isFalse();
    }

    /** Die UNIQUE-Regel aus V1__init.sql greift auch, wenn jemand am Service vorbei speichert. */
    @Test
    void database_rejectsDuplicateNames() {
        repository.saveAndFlush(new Company("ACME GmbH", null, null));

        assertThatThrownBy(() -> repository.saveAndFlush(new Company("ACME GmbH", null, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
