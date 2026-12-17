package io.github.davidr582.jobtracker.activity;

/** Art einer Aktivität. Die deutschen Texte stehen in messages.properties (activity.CALL …). */
public enum ActivityType {
    /** Telefonat mit der Firma. */
    CALL,
    /** Mail geschrieben oder bekommen. */
    EMAIL,
    /** Nach dem Stand gefragt, z. B. nach dem Hinweis "Nachfassen?". */
    FOLLOW_UP,
    /** Eigene Notiz, kein Kontakt mit der Firma. */
    NOTE;

    /**
     * Zählt diese Aktivität als "es hat sich etwas getan" für den Hinweis "Nachfassen?"?
     * Eine eigene Notiz nicht: Sie ändert nichts daran, dass die Firma sich nicht meldet.
     */
    public boolean isContact() {
        return this != NOTE;
    }
}
