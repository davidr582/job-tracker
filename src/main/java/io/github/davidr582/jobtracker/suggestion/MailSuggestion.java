package io.github.davidr582.jobtracker.suggestion;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.common.AuditableEntity;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.interview.InterviewType;
import io.github.davidr582.jobtracker.suggestion.dto.SuggestionRequest;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Ein Vorschlag, den ein Agent aus einer Mail abgeleitet hat.
 *
 * <p><b>Warum nicht direkt die Bewerbung ändern?</b> Ein Agent kann sich irren: Eine
 * Newsletter-Mail von LinkedIn ist keine Absage. Darum landet alles erst hier und
 * wird erst übernommen, wenn der Mensch zustimmt ("Human in the Loop"). Der Agent
 * braucht dafür nur das Recht, Vorschläge einzureichen, nicht das, Bewerbungen zu ändern.
 *
 * <p>Die Felder sind bewusst nur Text und Werte, keine Verknüpfung zu Firma oder
 * Bewerbung: Der Agent kennt die IDs in der App nicht. Die Zuordnung passiert erst
 * beim Übernehmen (siehe SuggestionService).
 */
@Entity
@Table(name = "mail_suggestion")
public class MailSuggestion extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long ownerId;

    @Column(nullable = false, updatable = false, length = 200)
    private String externalId;

    private Instant receivedAt;

    @Column(length = 300)
    private String subject;

    @Column(length = 2048)
    private String mailUrl;

    @Column(nullable = false)
    private String companyName;

    private String position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    private LocalDate appliedOn;

    private Instant interviewAt;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private InterviewType interviewType;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ApplicationSource source;

    @Column(length = 2048)
    private String jobUrl;

    @Column(length = 2000)
    private String summary;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SuggestionState state = SuggestionState.PENDING;

    private Long applicationId;

    protected MailSuggestion() {
    }

    public MailSuggestion(Long ownerId, SuggestionRequest request) {
        this.ownerId = ownerId;
        this.externalId = request.externalId().strip();
        this.receivedAt = toInstant(request.receivedAt());
        this.subject = request.subject();
        this.mailUrl = request.mailUrl();
        this.companyName = request.companyName().strip();
        this.position = request.position() == null || request.position().isBlank() ? null : request.position().strip();
        this.status = request.status();
        this.appliedOn = request.appliedOn();
        this.interviewAt = toInstant(request.interviewAt());
        this.interviewType = request.interviewType();
        this.source = request.source();
        this.jobUrl = request.jobUrl();
        this.summary = request.summary();
    }

    /** Ein Vorschlag wird genau einmal entschieden. Ein zweiter Klick (z. B. in einem alten Tab) ergibt 409. */
    public void accept(Long applicationId) {
        requirePending();
        this.state = SuggestionState.ACCEPTED;
        this.applicationId = applicationId;
    }

    public void dismiss() {
        requirePending();
        this.state = SuggestionState.DISMISSED;
    }

    private void requirePending() {
        if (state != SuggestionState.PENDING) {
            throw new ConflictException("Dieser Vorschlag wurde schon bearbeitet.");
        }
    }

    private static Instant toInstant(OffsetDateTime value) {
        return value == null ? null : value.toInstant();
    }

    public Long getId() {
        return id;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getExternalId() {
        return externalId;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public String getSubject() {
        return subject;
    }

    public String getMailUrl() {
        return mailUrl;
    }

    public String getCompanyName() {
        return companyName;
    }

    public String getPosition() {
        return position;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public LocalDate getAppliedOn() {
        return appliedOn;
    }

    public Instant getInterviewAt() {
        return interviewAt;
    }

    public InterviewType getInterviewType() {
        return interviewType;
    }

    public ApplicationSource getSource() {
        return source;
    }

    public String getJobUrl() {
        return jobUrl;
    }

    public String getSummary() {
        return summary;
    }

    public SuggestionState getState() {
        return state;
    }

    public Long getApplicationId() {
        return applicationId;
    }
}
