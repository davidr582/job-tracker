package io.github.davidr582.jobtracker.company;

import io.github.davidr582.jobtracker.common.AuditableEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Eine Firma, bei der man sich bewerben kann.
 *
 * <p>Die Beziehung zu Bewerbungen ist bewusst nur in eine Richtung abgebildet
 * (JobApplication → Company). Eine Liste aller Bewerbungen hier drin würde beim
 * Laden einer Firma schnell viele Daten mitziehen. Wer die Bewerbungen einer Firma
 * braucht, fragt das Repository.
 */
@Entity
@Table(name = "company")
public class Company extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * ID des Nutzers, dem die Firma gehört.
     *
     * <p>Bewusst nur die ID und keine {@code @ManyToOne UserAccount}-Beziehung: Das
     * Firmen-Paket muss so nichts vom Nutzer-Paket wissen, und wir brauchen hier nie
     * mehr als die ID. {@code updatable = false}: Eine Firma wechselt nie den Besitzer.
     */
    @Column(name = "owner_id", nullable = false, updatable = false)
    private Long ownerId;

    /** Eindeutig pro Nutzer, siehe uk_company_owner_name in V4. */
    @Column(nullable = false)
    private String name;

    @Column(length = 2048)
    private String website;

    private String location;

    protected Company() {
    }

    public Company(Long ownerId, String name, String website, String location) {
        this.ownerId = ownerId;
        this.name = name;
        this.website = website;
        this.location = location;
    }

    public Long getId() {
        return id;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getWebsite() {
        return website;
    }

    public void setWebsite(String website) {
        this.website = website;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }
}
