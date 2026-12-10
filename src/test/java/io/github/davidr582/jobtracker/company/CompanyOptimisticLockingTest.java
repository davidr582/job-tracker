package io.github.davidr582.jobtracker.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Zeigt @Version mit echten, getrennten Transaktionen, so wie bei zwei Nutzern,
 * die fast gleichzeitig speichern.
 *
 * <p>{@code @Transactional(NOT_SUPPORTED)} schaltet die Test-Transaktion von
 * {@code @DataJpaTest} ab: Jeder Repository-Aufruf ist hier eine eigene, sofort
 * abgeschlossene Transaktion. Darum bleiben die Daten danach stehen. Eindeutige
 * E-Mails verhindern, dass sie anderen Tests in die Quere kommen.
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CompanyOptimisticLockingTest {

    @Autowired
    private CompanyRepository companies;

    @Autowired
    private UserAccountRepository users;

    @Test
    void secondWriterWithStaleCopy_isRejected() {
        Long owner = users.save(new UserAccount(UUID.randomUUID() + "@example.com", "hash", Role.USER)).getId();
        Long id = companies.save(new Company(owner, "Lock GmbH", null, null)).getId();

        // Anna und Ben laden beide denselben Stand (Version 0)
        Company annasCopy = companies.findById(id).orElseThrow();
        Company bensCopy = companies.findById(id).orElseThrow();
        assertThat(annasCopy.getVersion()).isZero();

        // Anna speichert zuerst → Version 1
        annasCopy.setLocation("Leipzig");
        assertThat(companies.save(annasCopy).getVersion()).isEqualTo(1);

        // Ben speichert seine veraltete Kopie (Version 0) → abgelehnt statt Annas Änderung zu überschreiben
        bensCopy.setLocation("Dresden");
        assertThatThrownBy(() -> companies.save(bensCopy))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);

        assertThat(companies.findById(id).orElseThrow().getLocation()).isEqualTo("Leipzig");
    }
}
