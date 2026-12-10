package io.github.davidr582.jobtracker.interview;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Alle Abfragen enthalten die Bewerbungs-ID. Ob die Bewerbung dem Nutzer gehört,
 * prüft der Service vorher. Ein Interview ist also nur über eine eigene Bewerbung
 * erreichbar.
 */
public interface InterviewRepository extends JpaRepository<Interview, Long> {

    List<Interview> findAllByApplicationIdOrderByScheduledAtAsc(Long applicationId);

    /** Nur Treffer, wenn das Interview auch wirklich zu DIESER Bewerbung gehört. */
    Optional<Interview> findByIdAndApplicationId(Long id, Long applicationId);
}
