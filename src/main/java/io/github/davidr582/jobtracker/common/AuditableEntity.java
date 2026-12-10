package io.github.davidr582.jobtracker.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Basisklasse für Entities mit Zeitstempeln.
 *
 * <p>{@code @MappedSuperclass}: Diese Klasse ist selbst keine Tabelle. Ihre Felder
 * werden aber zu Spalten in den Tabellen aller Unterklassen.
 *
 * <p>Hibernate setzt die Werte automatisch: createdAt beim ersten Speichern,
 * updatedAt bei jeder Änderung. {@link Instant} ist ein Zeitpunkt ohne Zeitzone
 * (immer UTC), so gibt es keine Verwirrung bei Sommer-/Winterzeit.
 */
@MappedSuperclass
public abstract class AuditableEntity {

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private Instant updatedAt;

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
