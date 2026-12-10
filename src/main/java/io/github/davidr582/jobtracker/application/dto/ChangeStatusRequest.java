package io.github.davidr582.jobtracker.application.dto;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import jakarta.validation.constraints.NotNull;

/**
 * Body für PATCH /api/applications/{id}/status, z. B. {"status": "INTERVIEW", "version": 3}.
 *
 * @param version optional, wie bei UpdateApplicationRequest
 */
public record ChangeStatusRequest(@NotNull ApplicationStatus status, Long version) {
}
