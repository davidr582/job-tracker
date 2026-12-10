package io.github.davidr582.jobtracker.contact;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Wie bei Interviews: Ob die Firma dem Nutzer gehört, prüft der Service vorher. */
public interface ContactRepository extends JpaRepository<Contact, Long> {

    List<Contact> findAllByCompanyIdOrderByNameAsc(Long companyId);

    Optional<Contact> findByIdAndCompanyId(Long id, Long companyId);
}
