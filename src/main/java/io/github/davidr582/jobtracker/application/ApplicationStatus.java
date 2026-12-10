package io.github.davidr582.jobtracker.application;

/**
 * Lebenszyklus einer Bewerbung.
 *
 * <p>Welche Übergänge erlaubt sind (z. B. nicht von REJECTED zurück zu APPLIED),
 * regeln wir in Etappe 2.
 */
public enum ApplicationStatus {
    /** Interessante Stelle, noch nicht beworben. */
    WISHLIST,
    /** Bewerbung abgeschickt. */
    APPLIED,
    /** Erste Rückmeldung, z. B. Telefon-Screening mit Recruiter. */
    SCREENING,
    /** Im Interviewprozess. */
    INTERVIEW,
    /** Angebot erhalten. */
    OFFER,
    /** Angebot angenommen. */
    ACCEPTED,
    /** Absage von der Firma. */
    REJECTED,
    /** Bewerbung selbst zurückgezogen. */
    WITHDRAWN
}
