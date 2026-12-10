package io.github.davidr582.jobtracker.application;

import java.time.LocalDate;

/**
 * Suchkriterien für Bewerbungen. Jedes Feld ist optional (null = egal).
 *
 * @param appliedFrom Bewerbungsdatum ab (einschließlich)
 * @param appliedTo   Bewerbungsdatum bis (einschließlich)
 */
public record ApplicationFilter(
        ApplicationStatus status,
        Long companyId,
        LocalDate appliedFrom,
        LocalDate appliedTo
) {

    public static ApplicationFilter forCompany(Long companyId) {
        return new ApplicationFilter(null, companyId, null, null);
    }
}
