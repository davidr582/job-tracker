package io.github.davidr582.jobtracker.application;

/**
 * Woher kam die Stelle? Grundlage für die Statistik "Erfolg nach Quelle".
 *
 * <p>Ein festes Enum statt Freitext: Sonst wären "LinkedIn", "linkedin" und
 * "Linked In" drei verschiedene Quellen, und die Statistik wäre wertlos.
 */
public enum ApplicationSource {
    /** Jobbörse wie StepStone oder Indeed */
    JOB_BOARD,
    LINKEDIN,
    /** Karriereseite der Firma */
    COMPANY_WEBSITE,
    /** Empfehlung durch Bekannte oder Mitarbeitende */
    REFERRAL,
    /** Ein Recruiter hat sich gemeldet */
    RECRUITER,
    /** Initiativbewerbung ohne Stellenanzeige */
    UNSOLICITED,
    OTHER
}
