package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse.CompanySummary;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import io.github.davidr582.jobtracker.company.Company;

/**
 * Übersetzt zwischen Entity und DTOs.
 *
 * <p>Bewusst von Hand geschrieben: Man sieht genau, welches Feld wohin geht.
 * Bei vielen Entities lohnt sich später ein Generator wie MapStruct.
 */
final class JobApplicationMapper {

    private JobApplicationMapper() {
        // nur statische Methoden, keine Instanzen
    }

    static JobApplication toEntity(CreateApplicationRequest request, Company company) {
        ApplicationStatus status = request.status() != null ? request.status() : ApplicationStatus.WISHLIST;
        return new JobApplication(
                request.position().strip(),
                company,
                status,
                request.jobUrl(),
                request.appliedOn(),
                request.notes());
    }

    static void updateEntity(JobApplication entity, UpdateApplicationRequest request, Company company) {
        entity.setPosition(request.position().strip());
        entity.setCompany(company);
        entity.setJobUrl(request.jobUrl());
        entity.setAppliedOn(request.appliedOn());
        entity.setNotes(request.notes());
    }

    static ApplicationResponse toResponse(JobApplication entity) {
        Company company = entity.getCompany();
        return new ApplicationResponse(
                entity.getId(),
                entity.getPosition(),
                new CompanySummary(company.getId(), company.getName()),
                entity.getStatus(),
                entity.getJobUrl(),
                entity.getAppliedOn(),
                entity.getNotes(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getVersion());
    }
}
