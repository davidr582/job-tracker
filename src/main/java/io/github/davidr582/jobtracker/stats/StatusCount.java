package io.github.davidr582.jobtracker.stats;

import io.github.davidr582.jobtracker.application.ApplicationStatus;

/**
 * Ergebnis einer JPQL-Abfrage mit "Konstruktor-Ausdruck":
 * {@code select new ...StatusCount(a.status, count(a)) from ...}.
 * Hibernate ruft für jede Ergebniszeile diesen Konstruktor auf. Typsicher, und
 * es werden keine Entities geladen.
 */
public record StatusCount(ApplicationStatus status, long count) {
}
