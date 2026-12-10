package io.github.davidr582.jobtracker.user;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    /** E-Mails werden immer kleingeschrieben gespeichert, deshalb genügt ein exakter Vergleich. */
    Optional<UserAccount> findByEmail(String email);

    boolean existsByEmail(String email);

    List<UserAccount> findAllByOrderByCreatedAtAsc();
}
