package io.github.davidr582.jobtracker.followup;

import io.github.davidr582.jobtracker.activity.ActivityType;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplication;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Eigenes, schmales Repository für {@link FollowUpService}.
 *
 * <p><b>Warum nicht im JobApplicationRepository?</b> Die Abfrage braucht Bewerbungen
 * UND Aktivitäten. Das Paket "activity" hängt aber schon von "application" ab (eine
 * Aktivität gehört zu einer Bewerbung). Stünde die Abfrage in "application", kennten
 * sich beide Pakete gegenseitig: ein Kreis. Das Paket "followup" darf beide kennen,
 * weil umgekehrt niemand "followup" braucht außer der Weboberfläche.
 *
 * <p>{@code Repository} statt {@code JpaRepository}: Es gibt nur diese eine Abfrage,
 * kein save, findAll oder delete. Spring Data erzeugt trotzdem die Umsetzung.
 */
public interface FollowUpRepository extends Repository<JobApplication, Long> {

    /**
     * Pro Bewerbung in einem der Status: Bewerbungsdatum, letzter Statuswechsel und
     * letzter Kontakt. Die beiden "max" stehen in Unterabfragen statt in Joins: Zwei
     * Joins auf zwei Listen würden die Zeilen vervielfachen (jeder Wechsel × jede Aktivität).
     */
    @Query("""
            select a.id as id,
                   a.appliedOn as appliedOn,
                   (select max(s.changedAt) from StatusChange s where s.application = a) as lastStatusChange,
                   (select max(x.occurredOn) from Activity x
                     where x.application = a and x.type in :contactTypes) as lastContactOn,
                   a.createdAt as createdAt
            from JobApplication a
            where a.ownerId = :ownerId and a.status in :statuses
            """)
    List<LastActivity> findLastActivities(@Param("ownerId") Long ownerId,
                                          @Param("statuses") Collection<ApplicationStatus> statuses,
                                          @Param("contactTypes") Collection<ActivityType> contactTypes);
}
