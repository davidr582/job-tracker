package io.github.davidr582.jobtracker.activity;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Wie bei Interviews enthalten alle Abfragen die Bewerbungs-ID. Ob die Bewerbung
 * dem Nutzer gehört, prüft der Service vorher.
 */
public interface ActivityRepository extends JpaRepository<Activity, Long> {

    /** Neueste zuerst; am selben Tag die zuletzt eingetragene oben. */
    List<Activity> findAllByApplicationIdOrderByOccurredOnDescIdDesc(Long applicationId);

    Optional<Activity> findByIdAndApplicationId(Long id, Long applicationId);
}
