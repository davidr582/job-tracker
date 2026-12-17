package io.github.davidr582.jobtracker.application;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Interface-Projektion (wie {@link TagUsage}): pro Bewerbung die Zeitpunkte, an denen
 * zuletzt etwas passiert ist. Grundlage für {@link FollowUpService}.
 */
public interface LastActivity {

    Long getId();

    /** Datum der Bewerbung, kann leer sein. */
    LocalDate getAppliedOn();

    /** Letzter Statuswechsel, leer, wenn es noch keinen gab. */
    Instant getLastStatusChange();

    /** Angelegt am, als Rückfall, wenn sonst nichts bekannt ist. */
    Instant getCreatedAt();
}
