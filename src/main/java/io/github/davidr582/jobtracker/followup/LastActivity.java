package io.github.davidr582.jobtracker.followup;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Interface-Projektion (wie {@code TagUsage}): pro Bewerbung die Zeitpunkte, an denen
 * zuletzt etwas passiert ist. Grundlage für {@link FollowUpService}.
 */
public interface LastActivity {

    Long getId();

    /** Datum der Bewerbung, kann leer sein. */
    LocalDate getAppliedOn();

    /** Letzter Statuswechsel, leer, wenn es noch keinen gab. */
    Instant getLastStatusChange();

    /** Letzte Aktivität mit Kontakt (Anruf, Mail, Nachfrage), leer, wenn es keine gab. */
    LocalDate getLastContactOn();

    /** Angelegt am, als Rückfall, wenn sonst nichts bekannt ist. */
    Instant getCreatedAt();
}
