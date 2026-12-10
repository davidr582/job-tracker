package io.github.davidr582.jobtracker.application;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;

/**
 * Eine Bewerbung, so wie sie in der Datenbank gespeichert wird (JPA-Entity).
 *
 * <p>Die Entity verlässt nie den Service. Nach außen (HTTP) gehen nur DTOs.
 */
@Entity
@Table(name = "job_application")
public class JobApplication {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String position;

    /** Vorerst ein einfacher Text. In Etappe 2 wird daraus eine eigene Entity Company. */
    @Column(nullable = false)
    private String company;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    @Column(length = 2048)
    private String jobUrl;

    /** Datum der Bewerbung. Bei WISHLIST noch leer. */
    private LocalDate appliedOn;

    @Column(length = 5000)
    private String notes;

    /** JPA braucht einen parameterlosen Konstruktor. "protected" hält ihn aus unserem Code fern. */
    protected JobApplication() {
    }

    public JobApplication(String position, String company, ApplicationStatus status,
                          String jobUrl, LocalDate appliedOn, String notes) {
        this.position = position;
        this.company = company;
        this.status = status;
        this.jobUrl = jobUrl;
        this.appliedOn = appliedOn;
        this.notes = notes;
    }

    public Long getId() {
        return id;
    }

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getCompany() {
        return company;
    }

    public void setCompany(String company) {
        this.company = company;
    }

    public ApplicationStatus getStatus() {
        return status;
    }

    public void setStatus(ApplicationStatus status) {
        this.status = status;
    }

    public String getJobUrl() {
        return jobUrl;
    }

    public void setJobUrl(String jobUrl) {
        this.jobUrl = jobUrl;
    }

    public LocalDate getAppliedOn() {
        return appliedOn;
    }

    public void setAppliedOn(LocalDate appliedOn) {
        this.appliedOn = appliedOn;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
