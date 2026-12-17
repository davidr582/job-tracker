package io.github.davidr582.jobtracker.followup;

import static io.github.davidr582.jobtracker.application.ApplicationStatus.APPLIED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.INTERVIEW;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.OFFER;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.SCREENING;

import io.github.davidr582.jobtracker.activity.ActivityType;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Findet Bewerbungen, bei denen man nachfassen sollte: Seit einiger Zeit (Standard
 * 28 Tage, Einstellung {@code jobtracker.follow-up.after-days}) ist nichts passiert.
 *
 * <p>"Etwas passiert" heißt: beworben, Status gewechselt oder Kontakt gehabt (Aktivität
 * vom Typ Anruf, Mail oder Nachfrage), je nachdem, was zuletzt war. Eigene Notizen
 * zählen nicht. Nur Bewerbungen, bei denen man auf eine Antwort wartet, kommen in Frage. Auf
 * der Merkliste wartet man auf niemanden, und abgeschlossene sind erledigt.
 *
 * <p>Die eigentliche Rechnung steckt in den statischen Methoden. Die lassen sich
 * ohne Datenbank und ohne Spring testen.
 */
@Service
@Transactional(readOnly = true)
public class FollowUpService {

    /** Status, in denen man auf eine Rückmeldung wartet. */
    static final Set<ApplicationStatus> WAITING = EnumSet.of(APPLIED, SCREENING, INTERVIEW, OFFER);

    /** Aktivitäten, die als Kontakt zählen (alle außer Notizen). */
    static final Set<ActivityType> CONTACT = EnumSet.copyOf(
            Arrays.stream(ActivityType.values()).filter(ActivityType::isContact).toList());

    private final FollowUpRepository repository;
    private final Clock clock;
    private final int afterDays;

    public FollowUpService(FollowUpRepository repository, Clock clock,
                           @Value("${jobtracker.follow-up.after-days:28}") int afterDays) {
        this.repository = repository;
        this.clock = clock;
        this.afterDays = afterDays;
    }

    /**
     * Die überfälligen Bewerbungen eines Nutzers: ID → Tage ohne Aktivität.
     * Eine Abfrage für alle, damit das Board nicht pro Karte nachfragen muss.
     */
    public Map<Long, Long> overdue(Long ownerId) {
        LocalDate today = LocalDate.now(clock);
        Map<Long, Long> result = new HashMap<>();
        for (LastActivity activity : repository.findLastActivities(ownerId, WAITING, CONTACT)) {
            long days = ChronoUnit.DAYS.between(lastActivity(activity, clock.getZone()), today);
            if (days >= afterDays) {
                result.put(activity.getId(), days);
            }
        }
        return result;
    }

    /** Das späteste bekannte Datum: Bewerbung, Statuswechsel, Kontakt oder (falls nichts davon) Anlage. */
    static LocalDate lastActivity(LastActivity activity, ZoneId zone) {
        return Stream.of(activity.getAppliedOn(), toDate(activity.getLastStatusChange(), zone),
                        activity.getLastContactOn())
                .filter(Objects::nonNull)
                .max(LocalDate::compareTo)
                .orElseGet(() -> toDate(activity.getCreatedAt(), zone));
    }

    private static LocalDate toDate(Instant instant, ZoneId zone) {
        return instant == null ? null : LocalDate.ofInstant(instant, zone);
    }
}
