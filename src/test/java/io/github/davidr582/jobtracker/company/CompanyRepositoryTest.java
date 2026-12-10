package io.github.davidr582.jobtracker.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import org.junit.jupiter.api.BeforeEach;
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

    /** Zwei echte Nutzer: owner_id ist ein Fremdschlüssel auf user_account. */
    private Long anna;
    private Long ben;

    @BeforeEach
    void setUp() {
        anna = em.persist(new UserAccount("anna@example.com", "hash", Role.USER)).getId();
        ben = em.persist(new UserAccount("ben@example.com", "hash", Role.USER)).getId();
    }

    @Test
    void existsByOwnerIdAndNameIgnoreCase_ignoresCase_andOnlyLooksAtOwnCompanies() {
        em.persist(new Company(anna, "ACME GmbH", null, null));

        assertThat(repository.existsByOwnerIdAndNameIgnoreCase(anna, "acme gmbh")).isTrue();
        assertThat(repository.existsByOwnerIdAndNameIgnoreCase(anna, "ACME AG")).isFalse();
        assertThat(repository.existsByOwnerIdAndNameIgnoreCase(ben, "ACME GmbH")).isFalse();
    }

    @Test
    void existsByOwnerIdAndNameIgnoreCaseAndIdNot_ignoresTheCompanyItself() {
        Company acme = em.persist(new Company(anna, "ACME GmbH", null, null));
        Company other = em.persist(new Company(anna, "Other", null, null));

        assertThat(repository.existsByOwnerIdAndNameIgnoreCaseAndIdNot(anna, "ACME GmbH", acme.getId())).isFalse();
        assertThat(repository.existsByOwnerIdAndNameIgnoreCaseAndIdNot(anna, "ACME GmbH", other.getId())).isTrue();
    }

    @Test
    void findAllByOwnerIdOrderByNameAsc_sortsAlphabetically_andSkipsForeignCompanies() {
        em.persist(new Company(anna, "Zeta", null, null));
        em.persist(new Company(anna, "Alpha", null, null));
        em.persist(new Company(ben, "Bens Firma", null, null));
        em.persist(new Company(anna, "Mitte", null, null));

        assertThat(repository.findAllByOwnerIdOrderByNameAsc(anna)).extracting(Company::getName)
                .containsExactly("Alpha", "Mitte", "Zeta");
    }

    @Test
    void findByIdAndOwnerId_findsOwnCompanyOnly() {
        Company acme = em.persist(new Company(anna, "ACME GmbH", null, null));

        assertThat(repository.findByIdAndOwnerId(acme.getId(), anna)).contains(acme);
        assertThat(repository.findByIdAndOwnerId(acme.getId(), ben)).isEmpty();
    }

    @Test
    void hasApplications_detectsLinkedApplications() {
        Company withApplication = em.persist(new Company(anna, "Mit", null, null));
        Company without = em.persist(new Company(anna, "Ohne", null, null));
        em.persist(new JobApplication("Dev", withApplication, ApplicationStatus.APPLIED, null, null, null));

        assertThat(repository.hasApplications(withApplication.getId())).isTrue();
        assertThat(repository.hasApplications(without.getId())).isFalse();
    }

    /** Die UNIQUE-Regel aus V4 greift auch, wenn jemand am Service vorbei speichert. */
    @Test
    void database_rejectsDuplicateNamesOfSameOwner() {
        repository.saveAndFlush(new Company(anna, "ACME GmbH", null, null));

        assertThatThrownBy(() -> repository.saveAndFlush(new Company(anna, "ACME GmbH", null, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void database_allowsSameNameForDifferentOwners() {
        repository.saveAndFlush(new Company(anna, "ACME GmbH", null, null));
        repository.saveAndFlush(new Company(ben, "ACME GmbH", null, null));

        assertThat(repository.findAllByOwnerIdOrderByNameAsc(ben)).hasSize(1);
    }

    /** Ohne Besitzer geht nichts: NOT NULL aus V4. */
    @Test
    void database_rejectsCompanyWithoutOwner() {
        assertThatThrownBy(() -> repository.saveAndFlush(new Company(null, "Niemandes GmbH", null, null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
