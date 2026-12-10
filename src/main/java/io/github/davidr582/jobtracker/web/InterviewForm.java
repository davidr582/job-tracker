package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.interview.InterviewType;
import io.github.davidr582.jobtracker.interview.dto.InterviewRequest;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Formular für ein neues Interview.
 *
 * <p>{@code <input type="datetime-local">} liefert Datum und Uhrzeit OHNE Zeitzone
 * ("2026-12-15T10:00"). Gemeint ist deutsche Zeit, darum rechnen wir sie mit der Zone
 * der Oberfläche in einen eindeutigen Zeitpunkt um.
 */
public class InterviewForm {

    private LocalDateTime scheduledAt;
    private InterviewType type = InterviewType.VIDEO;
    private String location;
    private String notes;

    public InterviewRequest toRequest(ZoneId zone) {
        return new InterviewRequest(
                scheduledAt == null ? null : scheduledAt.atZone(zone).toOffsetDateTime(),
                type,
                location == null || location.isBlank() ? null : location.strip(),
                notes == null || notes.isBlank() ? null : notes.strip(),
                null);
    }

    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    public InterviewType getType() { return type; }
    public void setType(InterviewType type) { this.type = type; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
