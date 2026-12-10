package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.common.AuditableEntity;
import io.github.davidr582.jobtracker.company.Company;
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
 * Eine Bewerbung, so wie sie in der Datenbank gespeichert wird (JPA-Entity).
 *
 * <p>Die Entity verlässt nie den Service. Nach außen (HTTP) gehen nur DTOs.
 */
@Entity
@Table(name = "job_application")
public class JobApplication extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String position;

    /**
     * n:1-Beziehung: Viele Bewerbungen gehören zu einer Firma.
     *
     * <p>LAZY: Die Firma wird erst aus der Datenbank geladen, wenn jemand auf sie
     * zugreift. (Der JPA-Standard für @ManyToOne ist EAGER, also "immer sofort
     * mitladen". Das ist selten gewollt und schwer wieder loszuwerden.)
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApplicationStatus status;

    @Column(length = 2048)
    private String jobUrl;

    /** Datum der Bewerbung. Bei WISHLIST noch leer. */
    private LocalDate appliedOn;

    @Column(length = 5000)
    private String notes;

    protected JobApplication() {
    }

    public JobApplication(String position, Company company, ApplicationStatus status,
                          String jobUrl, LocalDate appliedOn, String notes) {
        this.position = position;
        this.company = company;
        this.status = status;
        this.jobUrl = jobUrl;
        this.appliedOn = appliedOn;
        this.notes = notes;
    }

    /**
     * Wechselt den Status, aber nur, wenn der Übergang erlaubt ist.
     *
     * <p>Die Regel steckt hier in der Entity selbst und nicht im Service. So kann
     * niemand den Status an den Regeln vorbei ändern: Es gibt bewusst keinen
     * setStatus().
     *
     * @param today wird übergeben statt LocalDate.now() aufzurufen, damit Tests
     *              ein festes Datum verwenden können
     */
    public void changeStatus(ApplicationStatus target, LocalDate today) {
        if (target == status) {
            return; // nichts zu tun, kein Fehler
        }
        if (!status.canTransitionTo(target)) {
            throw new InvalidStatusTransitionException(status, target);
        }
        if (status == ApplicationStatus.WISHLIST && target == ApplicationStatus.APPLIED && appliedOn == null) {
            appliedOn = today;
        }
        status = target;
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

    public Company getCompany() {
        return company;
    }

    public void setCompany(Company company) {
        this.company = company;
    }

    public ApplicationStatus getStatus() {
        return status;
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
