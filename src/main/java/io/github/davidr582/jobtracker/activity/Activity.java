package io.github.davidr582.jobtracker.activity;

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
import java.time.LocalDate;

/**
 * Ein datierter Eintrag zu einer Bewerbung: "Anruf mit Recruiterin", "Mail mit Unterlagen".
 *
 * <p>Wie bei {@code Interview} geht die Beziehung nur von hier zur Bewerbung. Die
 * Bewerbung kennt ihre Aktivitäten nicht, das Paket "application" bleibt davon frei.
 *
 * <p>Es gibt keine Setter: Ein Eintrag beschreibt etwas, das passiert ist. Wer sich
 * vertippt hat, löscht ihn und legt ihn neu an.
 */
@Entity
@Table(name = "activity")
public class Activity extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false)
    private JobApplication application;

    @Column(nullable = false)
    private LocalDate occurredOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ActivityType type;

    @Column(nullable = false, length = 2000)
    private String text;

    protected Activity() {
    }

    public Activity(JobApplication application, LocalDate occurredOn, ActivityType type, String text) {
        this.application = application;
        this.occurredOn = occurredOn;
        this.type = type;
        this.text = text;
    }

    public Long getId() {
        return id;
    }

    public JobApplication getApplication() {
        return application;
    }

    public LocalDate getOccurredOn() {
        return occurredOn;
    }

    public ActivityType getType() {
        return type;
    }

    public String getText() {
        return text;
    }
}
