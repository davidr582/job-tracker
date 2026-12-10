package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Das, was die API über eine Bewerbung zurückgibt.
 *
 * <p>Die Firma steckt als kleines verschachteltes Objekt drin (ID und Name). So
 * muss ein Client nicht für jede Bewerbung extra die Firma abfragen.
 */
public record ApplicationResponse(
        Long id,
        String position,
        CompanySummary company,
        ApplicationStatus status,
        ApplicationSource source,
        String jobUrl,
        LocalDate appliedOn,
        String notes,
        List<String> tags,
        Instant createdAt,
        Instant updatedAt,
        Long version
) {

    public record CompanySummary(Long id, String name) {
    }
}
