package io.github.davidr582.jobtracker.application;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lebenszyklus einer Bewerbung, inklusive der erlaubten Übergänge.
 *
 * <pre>
 * von        → erlaubt nach
 * WISHLIST   → APPLIED, WITHDRAWN
 * APPLIED    → SCREENING, INTERVIEW, OFFER, REJECTED, WITHDRAWN
 * SCREENING  → INTERVIEW, OFFER, REJECTED, WITHDRAWN
 * INTERVIEW  → OFFER, REJECTED, WITHDRAWN
 * OFFER      → ACCEPTED, REJECTED, WITHDRAWN
 * ACCEPTED, REJECTED, WITHDRAWN → nichts (Endzustände)
 * </pre>
 * Man kann Schritte überspringen (APPLIED → OFFER), aber nicht zurückgehen. Einen
 * versehentlichen Wechsel macht {@link JobApplication#undoLastStatusChange} rückgängig.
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
    /** Bewerbung selbst zurückgezogen (oder Angebot abgelehnt). */
    WITHDRAWN;

    /**
     * Die Status, in die man von hier aus wechseln darf.
     *
     * <p>Ein switch-Ausdruck ohne default: Kommt ein neuer Status dazu, meldet der
     * Compiler hier einen Fehler, bis seine Übergänge festgelegt sind.
     */
    public Set<ApplicationStatus> allowedNextStatuses() {
        return switch (this) {
            case WISHLIST -> EnumSet.of(APPLIED, WITHDRAWN);
            case APPLIED -> EnumSet.of(SCREENING, INTERVIEW, OFFER, REJECTED, WITHDRAWN);
            case SCREENING -> EnumSet.of(INTERVIEW, OFFER, REJECTED, WITHDRAWN);
            case INTERVIEW -> EnumSet.of(OFFER, REJECTED, WITHDRAWN);
            case OFFER -> EnumSet.of(ACCEPTED, REJECTED, WITHDRAWN);
            case ACCEPTED, REJECTED, WITHDRAWN -> EnumSet.noneOf(ApplicationStatus.class);
        };
    }

    public boolean canTransitionTo(ApplicationStatus target) {
        return allowedNextStatuses().contains(target);
    }

    public boolean isFinal() {
        return allowedNextStatuses().isEmpty();
    }
}
