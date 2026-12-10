package io.github.davidr582.jobtracker.user;

/**
 * Rollen bestimmen, was ein Nutzer darf (Autorisierung).
 *
 * <p>Spring Security erwartet Rollen als "Authorities" mit dem Präfix "ROLE_",
 * also ROLE_USER und ROLE_ADMIN. Das Präfix ergänzt die JWT-Konfiguration.
 */
public enum Role {
    /** Normaler Nutzer: sieht und bearbeitet nur eigene Daten. */
    USER,
    /** Administrator: darf zusätzlich die Admin-Endpunkte unter /api/admin nutzen. */
    ADMIN
}
