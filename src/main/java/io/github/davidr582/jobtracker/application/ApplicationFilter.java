package io.github.davidr582.jobtracker.application;

import java.time.LocalDate;

/**
 * Suchkriterien für Bewerbungen. Jedes Feld ist optional (null = egal).
 *
 * @param appliedFrom Bewerbungsdatum ab (einschließlich)
 * @param appliedTo   Bewerbungsdatum bis (einschließlich)
 * @param source      nur Bewerbungen aus dieser Quelle
 * @param tag         nur Bewerbungen mit diesem Tag (Groß-/Kleinschreibung egal)
 */
public record ApplicationFilter(
        ApplicationStatus status,
        Long companyId,
        LocalDate appliedFrom,
        LocalDate appliedTo,
        ApplicationSource source,
        String tag
) {

    /** Kurzform ohne Quelle und Tag. */
    public ApplicationFilter(ApplicationStatus status, Long companyId, LocalDate appliedFrom, LocalDate appliedTo) {
        this(status, companyId, appliedFrom, appliedTo, null, null);
    }

    public static ApplicationFilter forCompany(Long companyId) {
        return new ApplicationFilter(null, companyId, null, null);
    }
}
