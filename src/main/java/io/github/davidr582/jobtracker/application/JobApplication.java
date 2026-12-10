package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.common.AuditableEntity;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.company.Company;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import org.hibernate.annotations.BatchSize;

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

    /**
     * Besitzer, immer derselbe wie der der Firma (siehe Konstruktor und setCompany).
     * Steht trotzdem als eigene Spalte hier, damit "meine Bewerbungen" ohne Join
     * auf die Firma gefiltert werden können.
     */
    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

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

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ApplicationSource source;

    /**
     * Tags als einfache Strings: {@code @ElementCollection} speichert sie in einer
     * eigenen Tabelle, ohne dass "Tag" eine eigene Entity mit ID sein muss.
     *
     * <p><b>{@code @BatchSize} gegen N+1:</b> Die Tags sind LAZY. Zeigt eine Seite 20
     * Bewerbungen samt Tags an, bräuchte Hibernate sonst 20 einzelne Abfragen.
     * Mit BatchSize lädt es beim ersten Zugriff die Tags von bis zu 50 Bewerbungen
     * auf einmal ({@code ... WHERE application_id IN (?, ?, ...)}).
     *
     * <p>Warum nicht wie bei der Firma per {@code @EntityGraph} mitladen? Eine
     * Collection per JOIN mitzuladen vervielfacht die Zeilen. Dann kann die Datenbank
     * nicht mehr richtig "Seite 2 mit 20 Einträgen" liefern, und Hibernate würde
     * ALLE Zeilen laden und im Speicher blättern.
     */
    @ElementCollection
    @CollectionTable(name = "job_application_tag", joinColumns = @JoinColumn(name = "application_id"))
    @Column(name = "tag", length = 50, nullable = false)
    @BatchSize(size = 50)
    private Set<String> tags = new HashSet<>();

    /**
     * 1:n zur Historie. {@code mappedBy}: Die Fremdschlüsselspalte gehört der
     * StatusChange-Tabelle, hier ist nur die "Rückrichtung".
     *
     * <p>{@code cascade = ALL}: Neue Einträge werden zusammen mit der Bewerbung
     * gespeichert, und beim Löschen der Bewerbung verschwinden sie mit.
     * Die Liste ist LAZY (Standard bei Collections): Sie wird nur geladen, wenn
     * jemand sie wirklich liest.
     *
     * <p>{@code orphanRemoval = true}: Fliegt ein Eintrag aus der Liste (nur über
     * {@link #undoLastStatusChange}), löscht Hibernate auch seine Zeile.
     */
    @OneToMany(mappedBy = "application", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC, id ASC")
    private List<StatusChange> statusChanges = new ArrayList<>();

    protected JobApplication() {
    }

    public JobApplication(String position, Company company, ApplicationStatus status,
                          String jobUrl, LocalDate appliedOn, String notes) {
        // Die Bewerbung gehört automatisch dem Besitzer ihrer Firma. So KANN es gar
        // keine Bewerbung geben, die Anna gehört, aber auf Bens Firma zeigt.
        this.ownerId = company.getOwnerId();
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
     * <p>Jeder echte Wechsel landet automatisch in der Historie. Weil das hier
     * passiert und nicht im Service, kann kein Wechsel "vergessen" werden.
     *
     * @param clock wird übergeben statt Instant.now() aufzurufen, damit Tests eine
     *              feste Uhrzeit verwenden können
     */
    public void changeStatus(ApplicationStatus target, Clock clock) {
        if (target == status) {
            return; // nichts zu tun, kein Fehler, kein Historien-Eintrag
        }
        if (!status.canTransitionTo(target)) {
            throw new InvalidStatusTransitionException(status, target);
        }
        if (status == ApplicationStatus.WISHLIST && target == ApplicationStatus.APPLIED && appliedOn == null) {
            appliedOn = LocalDate.now(clock);
        }
        statusChanges.add(new StatusChange(this, status, target, clock.instant()));
        status = target;
    }

    /**
     * Macht den letzten Statuswechsel rückgängig, z. B. nach einem Verklicker auf dem Board.
     *
     * <p>Der Eintrag wird aus der Historie <b>gelöscht</b>, nicht durch einen Gegen-Eintrag
     * ausgeglichen. Ein Versehen ist nie passiert und soll auch nicht in der Statistik
     * auftauchen ("hat je ein Interview erreicht" fragt die Historie ab).
     *
     * <p>Rückwärts geht es also nur Schritt für Schritt über die Historie, nicht frei
     * in jeden beliebigen Status. So bleibt die Historie stimmig: Jeder Eintrag führt
     * vom Status des vorigen weiter.
     *
     * <p>Hatte der rückgängig gemachte Wechsel WISHLIST → APPLIED das Bewerbungsdatum
     * automatisch gesetzt (es ist das Datum des Wechsels), wird es wieder geleert.
     *
     * @param clock für die Zeitzone, in der das Datum des Wechsels bestimmt wird
     * @throws ConflictException wenn es keinen Wechsel zum Rückgängigmachen gibt
     */
    public void undoLastStatusChange(Clock clock) {
        if (statusChanges.isEmpty()) {
            throw new ConflictException("Es gibt keinen Statuswechsel, der sich rückgängig machen lässt");
        }
        StatusChange last = statusChanges.removeLast();
        status = last.getFromStatus();
        if (last.getToStatus() == ApplicationStatus.APPLIED && status == ApplicationStatus.WISHLIST
                && appliedOn != null
                && appliedOn.equals(LocalDate.ofInstant(last.getChangedAt(), clock.getZone()))) {
            appliedOn = null;
        }
    }

    public ApplicationSource getSource() {
        return source;
    }

    public void setSource(ApplicationSource source) {
        this.source = source;
    }

    /** Die Tags, alphabetisch sortiert und nur lesbar. Ändern über {@link #replaceTags}. */
    public SortedSet<String> getTags() {
        return Collections.unmodifiableSortedSet(new TreeSet<>(tags));
    }

    /**
     * Ersetzt alle Tags. Sie werden vereinheitlicht ("  Remote " → "remote"), damit
     * der Filter ?tag=remote auch "Remote" findet. Doppelte fallen dabei weg.
     *
     * <p>Wir ändern die vorhandene Menge (clear + add), statt eine neue zuzuweisen:
     * Hibernate verfolgt die Änderungen an SEINER Menge und schreibt nur das Nötige.
     */
    public void replaceTags(Collection<String> newTags) {
        tags.clear();
        if (newTags != null) {
            newTags.stream().map(JobApplication::normalizeTag).forEach(tags::add);
        }
    }

    public static String normalizeTag(String tag) {
        return tag.strip().toLowerCase(Locale.ROOT);
    }

    /** Die Historie, älteste zuerst. Nur lesbar, Einträge entstehen über changeStatus. */
    public List<StatusChange> getStatusChanges() {
        return Collections.unmodifiableList(statusChanges);
    }

    public Long getId() {
        return id;
    }

    public Long getOwnerId() {
        return ownerId;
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

    /**
     * Ordnet die Bewerbung einer anderen Firma zu, aber nur einer des gleichen
     * Besitzers. Der Service lädt die Firma ohnehin schon nutzerbezogen. Diese
     * Prüfung ist das Sicherheitsnetz, falls das einmal jemand vergisst.
     */
    public void setCompany(Company company) {
        if (!ownerId.equals(company.getOwnerId())) {
            throw new IllegalArgumentException("Firma gehört einem anderen Nutzer");
        }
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
