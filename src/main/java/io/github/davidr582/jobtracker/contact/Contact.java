package io.github.davidr582.jobtracker.contact;

import io.github.davidr582.jobtracker.common.AuditableEntity;
import io.github.davidr582.jobtracker.company.Company;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Ein Ansprechpartner bei einer Firma. Gehört über die Firma einem Nutzer. */
@Entity
@Table(name = "contact")
public class Contact extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false, updatable = false)
    private Company company;

    @Column(nullable = false)
    private String name;

    /** Funktion, z. B. "Recruiterin" oder "Teamlead Backend". */
    private String role;

    private String email;

    @Column(length = 50)
    private String phone;

    @Column(length = 5000)
    private String notes;

    protected Contact() {
    }

    public Contact(Company company, String name, String role, String email, String phone, String notes) {
        this.company = company;
        update(name, role, email, phone, notes);
    }

    /** Ersetzt alle änderbaren Felder (für PUT). */
    public final void update(String name, String role, String email, String phone, String notes) {
        this.name = name;
        this.role = role;
        this.email = email;
        this.phone = phone;
        this.notes = notes;
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public String getName() {
        return name;
    }

    public String getRole() {
        return role;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getNotes() {
        return notes;
    }
}
