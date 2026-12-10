package io.github.davidr582.jobtracker.interview;

import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.common.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Ein Gesprächstermin zu einer Bewerbung.
 *
 * <p>Die Beziehung geht nur von hier zur Bewerbung (n:1). Die Bewerbung kennt
 * ihre Interviews nicht. Wer sie braucht, fragt das {@link InterviewRepository}.
 * So bleibt das Paket "application" frei von Wissen über Interviews.
 */
@Entity
@Table(name = "interview")
public class Interview extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Die Zuordnung ändert sich nie: Ein Interview wandert nicht zu einer anderen Bewerbung. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false)
    private JobApplication application;

    /** Zeitpunkt in UTC. Der Client schickt z. B. 2026-12-15T10:00:00+01:00. */
    @Column(nullable = false)
    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InterviewType type;

    /** Adresse oder Link zum Videocall. */
    private String location;

    @Column(length = 5000)
    private String notes;

    protected Interview() {
    }

    public Interview(JobApplication application, Instant scheduledAt, InterviewType type,
                     String location, String notes) {
        this.application = application;
        this.scheduledAt = scheduledAt;
        this.type = type;
        this.location = location;
        this.notes = notes;
    }

    /** Ersetzt alle änderbaren Felder (für PUT). */
    public void update(Instant scheduledAt, InterviewType type, String location, String notes) {
        this.scheduledAt = scheduledAt;
        this.type = type;
        this.location = location;
        this.notes = notes;
    }

    public Long getId() {
        return id;
    }

    public JobApplication getApplication() {
        return application;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public InterviewType getType() {
        return type;
    }

    public String getLocation() {
        return location;
    }

    public String getNotes() {
        return notes;
    }
}
