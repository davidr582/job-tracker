package io.github.davidr582.jobtracker.interview.dto;

import io.github.davidr582.jobtracker.interview.InterviewType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;

/**
 * Daten zum Anlegen (POST) und Ersetzen (PUT) eines Interviews.
 *
 * @param scheduledAt Datum und Uhrzeit MIT Zeitzone, z. B. {@code 2026-12-15T10:00:00+01:00}.
 *                    Ohne Zeitzone wäre "10 Uhr" mehrdeutig. Gespeichert wird in UTC.
 *                    Termine in der Vergangenheit sind erlaubt (zum Nachtragen).
 * @param version     nur bei PUT: Optimistic Locking, wie bei Bewerbungen
 */
public record InterviewRequest(
        @NotNull OffsetDateTime scheduledAt,
        @NotNull InterviewType type,
        @Size(max = 255) String location,
        @Size(max = 5000) String notes,
        Long version
) {
}
