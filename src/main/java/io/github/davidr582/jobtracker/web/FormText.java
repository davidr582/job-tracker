package io.github.davidr582.jobtracker.web;

/**
 * Hilfen für Text aus HTML-Formularen.
 *
 * <p>Ein leeres Eingabefeld schickt der Browser als {@code ""} mit, nicht als "fehlt".
 * In der Datenbank soll aber {@code null} stehen ("keine Angabe"), und Prüfungen wie
 * {@code @URL} sollen ein leeres Feld nicht bemängeln.
 */
final class FormText {

    private FormText() {
    }

    /** {@code null}, {@code ""} und reine Leerzeichen werden zu {@code null}; sonst ohne Rand-Leerzeichen. */
    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
