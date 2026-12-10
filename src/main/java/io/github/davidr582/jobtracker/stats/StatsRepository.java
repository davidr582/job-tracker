package io.github.davidr582.jobtracker.stats;

import io.github.davidr582.jobtracker.application.JobApplication;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Nur lesende Auswertungen. {@link Repository} (statt JpaRepository) bietet
 * KEINE fertigen Methoden wie save oder delete. Hier gibt es nur die Abfragen unten.
 *
 * <p>Alle Abfragen rechnen in der Datenbank (GROUP BY, count, avg). Nach Java
 * kommen nur die fertigen Zahlen, nie hunderte Bewerbungen zum Selberzählen.
 *
 * <p>Die Status-Listen ({@code :responseStatuses} usw.) kommen als Parameter aus
 * dem StatsService. So steht die Definition "was zählt als Rückmeldung" nur an
 * EINER Stelle in Java und nicht zusätzlich als Text im SQL.
 */
public interface StatsRepository extends Repository<JobApplication, Long> {

    /** JPQL mit Konstruktor-Ausdruck: Anzahl pro Status. */
    @Query("""
            select new io.github.davidr582.jobtracker.stats.StatusCount(a.status, count(a))
            from JobApplication a
            where a.ownerId = :ownerId
            group by a.status
            """)
    List<StatusCount> countByStatus(@Param("ownerId") Long ownerId);

    /** Ergebniszeile von {@link #countPerWeek}: eine Interface-Projektion. */
    interface WeekCount {
        LocalDate getWeekStart();

        long getCount();
    }

    /**
     * Native SQL, weil JPQL kein {@code date_trunc} kennt: PostgreSQL rundet jedes
     * Datum auf den Montag seiner Woche ab, danach wird pro Montag gezählt.
     * Wochen ohne Bewerbung fehlen im Ergebnis, die ergänzt der Service mit 0.
     *
     * <p>Der Alias steht in Anführungszeichen ("weekStart"), weil PostgreSQL
     * Namen sonst klein schreibt ("weekstart") und die Projektion ihn nicht fände.
     */
    @Query(nativeQuery = true, value = """
            SELECT CAST(date_trunc('week', a.applied_on) AS date) AS "weekStart",
                   count(*)                                       AS "count"
            FROM job_application a
            WHERE a.owner_id = :ownerId
              AND a.applied_on >= :from
            GROUP BY 1
            ORDER BY 1
            """)
    List<WeekCount> countPerWeek(@Param("ownerId") Long ownerId, @Param("from") LocalDate from);

    /** Ergebniszeile von {@link #successBySource}. {@code source} ist null bei unbekannter Quelle. */
    interface SourceSuccess {
        String getSource();

        long getApplications();

        long getResponses();

        long getInterviews();

        long getOffers();
    }

    /**
     * "Erfolg nach Quelle", in EINER Abfrage dank {@code count(*) FILTER (WHERE ...)}:
     * Das zählt pro Gruppe nur die Zeilen, auf die die Bedingung passt. Ohne FILTER
     * bräuchte man vier Abfragen oder umständliche {@code sum(CASE WHEN ...)}.
     *
     * <p>"Hat eine Rückmeldung bekommen" heißt: Der Status ist JETZT ein Antwort-Status
     * ODER war es laut Historie irgendwann ({@code EXISTS}). Eine Bewerbung, die nach
     * dem Interview abgesagt wurde, zählt so trotzdem als "hatte Interview".
     *
     * <p>Gezählt werden nur abgeschickte Bewerbungen: mit Bewerbungsdatum oder mit
     * einem Status jenseits von Merkliste und Rückzug.
     */
    @Query(nativeQuery = true, value = """
            SELECT a.source AS "source",
                   count(*) AS "applications",
                   count(*) FILTER (WHERE a.status IN (:responseStatuses) OR EXISTS (
                       SELECT 1 FROM status_change s
                       WHERE s.application_id = a.id AND s.to_status IN (:responseStatuses))) AS "responses",
                   count(*) FILTER (WHERE a.status IN (:interviewStatuses) OR EXISTS (
                       SELECT 1 FROM status_change s
                       WHERE s.application_id = a.id AND s.to_status IN (:interviewStatuses))) AS "interviews",
                   count(*) FILTER (WHERE a.status IN (:offerStatuses) OR EXISTS (
                       SELECT 1 FROM status_change s
                       WHERE s.application_id = a.id AND s.to_status IN (:offerStatuses))) AS "offers"
            FROM job_application a
            WHERE a.owner_id = :ownerId
              AND (a.applied_on IS NOT NULL OR a.status NOT IN ('WISHLIST', 'WITHDRAWN'))
            GROUP BY a.source
            ORDER BY count(*) DESC, a.source
            """)
    List<SourceSuccess> successBySource(@Param("ownerId") Long ownerId,
                                        @Param("responseStatuses") Collection<String> responseStatuses,
                                        @Param("interviewStatuses") Collection<String> interviewStatuses,
                                        @Param("offerStatuses") Collection<String> offerStatuses);

    /** Ergebnis von {@link #responseTime}: Durchschnitt (null, wenn es keine Daten gibt) und Anzahl. */
    interface ResponseTime {
        Double getAverageDays();

        long getSamples();
    }

    /**
     * Durchschnittliche Tage vom Bewerbungsdatum bis zur ERSTEN Rückmeldung.
     *
     * <p>Die Unterabfrage {@code r} sucht pro Bewerbung den frühesten Wechsel in einen
     * Antwort-Status. In PostgreSQL ergibt "Datum minus Datum" direkt die Anzahl Tage.
     * Rückmeldungen, die (durch nachträglich geändertes Datum) VOR der Bewerbung
     * lägen, werden ignoriert.
     */
    @Query(nativeQuery = true, value = """
            SELECT avg(CAST(r.first_response AS date) - a.applied_on) AS "averageDays",
                   count(*)                                         AS "samples"
            FROM job_application a
            JOIN (SELECT s.application_id, min(s.changed_at) AS first_response
                  FROM status_change s
                  WHERE s.to_status IN (:responseStatuses)
                  GROUP BY s.application_id) r ON r.application_id = a.id
            WHERE a.owner_id = :ownerId
              AND a.applied_on IS NOT NULL
              AND CAST(r.first_response AS date) >= a.applied_on
            """)
    ResponseTime responseTime(@Param("ownerId") Long ownerId,
                              @Param("responseStatuses") Collection<String> responseStatuses);
}
