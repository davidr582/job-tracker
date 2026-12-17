package io.github.davidr582.jobtracker.application;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Datenbankzugriff für Bewerbungen.
 *
 * <p>{@link JpaSpecificationExecutor} ergänzt Methoden, die eine dynamische
 * Abfrage ({@link Specification}) entgegennehmen.
 *
 * <p><b>Das N+1-Problem und {@code @EntityGraph}:</b> Die Firma ist LAZY. Laden wir
 * 20 Bewerbungen und lesen danach von jeder den Firmennamen, feuert Hibernate
 * 1 Abfrage für die Bewerbungen + bis zu 20 einzelne Abfragen für die Firmen.
 * {@code @EntityGraph(attributePaths = "company")} sagt: "Lade die Firma hier gleich
 * per JOIN mit." Ergebnis: eine einzige Abfrage.
 */
public interface JobApplicationRepository extends JpaRepository<JobApplication, Long>,
        JpaSpecificationExecutor<JobApplication> {

    @Override
    @EntityGraph(attributePaths = "company")
    Page<JobApplication> findAll(Specification<JobApplication> spec, Pageable pageable);

    /**
     * Alle Tags eines Nutzers mit ihrer Häufigkeit, häufigste zuerst.
     * {@code join a.tags t}: Jedes Tag einer Bewerbung wird zu einer eigenen Zeile,
     * die dann nach Tag gruppiert und gezählt wird.
     */
    @Query("""
            select t as name, count(a) as count
            from JobApplication a join a.tags t
            where a.ownerId = :ownerId
            group by t
            order by count(a) desc, t asc
            """)
    List<TagUsage> countTagsByOwner(@Param("ownerId") Long ownerId);

    /**
     * Für {@link FollowUpService}: pro Bewerbung in einem der Status das Bewerbungsdatum
     * und der letzte Statuswechsel. {@code left join}, damit auch Bewerbungen ohne
     * Statuswechsel dabei sind (dann ist {@code max(s.changedAt)} leer).
     */
    @Query("""
            select a.id as id, a.appliedOn as appliedOn, max(s.changedAt) as lastStatusChange,
                   a.createdAt as createdAt
            from JobApplication a left join a.statusChanges s
            where a.ownerId = :ownerId and a.status in :statuses
            group by a.id, a.appliedOn, a.createdAt
            """)
    List<LastActivity> findLastActivities(@Param("ownerId") Long ownerId,
                                          @Param("statuses") Collection<ApplicationStatus> statuses);

    /** Eine Bewerbung, aber nur, wenn sie diesem Nutzer gehört. Sonst leer, also 404. */
    @EntityGraph(attributePaths = "company")
    Optional<JobApplication> findByIdAndOwnerId(Long id, Long ownerId);
}
