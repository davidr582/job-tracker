package io.github.davidr582.jobtracker.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Basisklasse für Entities mit Zeitstempeln und Versionsnummer.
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

    /**
     * Optimistic Locking: Hibernate zählt die Version bei jedem UPDATE hoch und
     * prüft im selben Befehl, dass niemand die Zeile inzwischen geändert hat
     * ({@code ... WHERE id = ? AND version = ?}). Es gibt bewusst keinen Setter.
     */
    @Version
    @Column(nullable = false)
    private Long version;

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    /**
     * Prüft die Version, die der Client zuletzt gesehen hat, gegen die aktuelle.
     *
     * <p>Warum zusätzlich zu {@code @Version}? Hibernate vergleicht nur mit der Version,
     * die es SELBST geladen hat, also mit dem Stand zu Beginn dieser Anfrage. Hat der
     * Client das Formular aber schon vor zehn Minuten geöffnet, muss man seine Version
     * von damals vergleichen. Das kann nur unser Code.
     *
     * @param expectedVersion Version aus dem Request; {@code null} heißt "nicht prüfen"
     * @throws VersionConflictException wenn sich die Daten inzwischen geändert haben
     */
    public void verifyVersion(Long expectedVersion) {
        if (expectedVersion != null && !expectedVersion.equals(version)) {
            throw new VersionConflictException(expectedVersion, version);
        }
    }
}
