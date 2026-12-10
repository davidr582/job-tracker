package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;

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

    static JobApplication toEntity(CreateApplicationRequest request) {
        ApplicationStatus status = request.status() != null ? request.status() : ApplicationStatus.WISHLIST;
        return new JobApplication(
                request.position(),
                request.company(),
                status,
                request.jobUrl(),
                request.appliedOn(),
                request.notes());
    }

    static void updateEntity(JobApplication entity, UpdateApplicationRequest request) {
        entity.setPosition(request.position());
        entity.setCompany(request.company());
        entity.setStatus(request.status());
        entity.setJobUrl(request.jobUrl());
        entity.setAppliedOn(request.appliedOn());
        entity.setNotes(request.notes());
    }

    static ApplicationResponse toResponse(JobApplication entity) {
        return new ApplicationResponse(
                entity.getId(),
                entity.getPosition(),
                entity.getCompany(),
                entity.getStatus(),
                entity.getJobUrl(),
                entity.getAppliedOn(),
                entity.getNotes());
    }
}
