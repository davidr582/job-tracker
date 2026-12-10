package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import java.time.LocalDate;

/**
 * Das, was die API über eine Bewerbung zurückgibt.
 */
public record ApplicationResponse(
        Long id,
        String position,
        String company,
        ApplicationStatus status,
        String jobUrl,
        LocalDate appliedOn,
        String notes
) {
}
