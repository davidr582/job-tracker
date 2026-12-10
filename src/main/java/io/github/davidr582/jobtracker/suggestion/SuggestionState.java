package io.github.davidr582.jobtracker.suggestion;

/** Was mit einem Vorschlag aus einer Mail passiert ist. */
public enum SuggestionState {
    /** Wartet auf die Entscheidung des Nutzers. */
    PENDING,
    /** Übernommen: Bewerbung angelegt oder aktualisiert. */
    ACCEPTED,
    /** Verworfen, z. B. weil der Agent eine Werbemail falsch verstanden hat. */
    DISMISSED
}
