package io.github.davidr582.jobtracker.application;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.jpa.domain.Specification;

/**
 * Baut aus einem {@link ApplicationFilter} eine dynamische Datenbankabfrage.
 *
 * <p>Das Problem: Jede Kombination von Filtern (nur Status, Status + Firma,
 * nur Zeitraum ...) bräuchte sonst eine eigene Repository-Methode. Eine
 * {@link Specification} setzt die WHERE-Bedingungen stattdessen zur Laufzeit
 * zusammen, nur für die Filter, die wirklich gesetzt sind.
 */
final class JobApplicationSpecifications {

    private JobApplicationSpecifications() {
    }

    /**
     * Nur Bewerbungen dieses Nutzers. Wird im Service IMMER mit {@link #matching}
     * verknüpft: {@code ownedBy(id).and(matching(filter))}. Steht absichtlich nicht im
     * ApplicationFilter, denn der kommt aus der URL, und dort darf niemand einen
     * fremden Besitzer eintragen können.
     */
    static Specification<JobApplication> ownedBy(Long ownerId) {
        return (root, query, cb) -> cb.equal(root.get("ownerId"), ownerId);
    }

    static Specification<JobApplication> matching(ApplicationFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> conditions = new ArrayList<>();
            if (filter.status() != null) {
                conditions.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.companyId() != null) {
                conditions.add(cb.equal(root.get("company").get("id"), filter.companyId()));
            }
            if (filter.appliedFrom() != null) {
                conditions.add(cb.greaterThanOrEqualTo(root.get("appliedOn"), filter.appliedFrom()));
            }
            if (filter.appliedTo() != null) {
                conditions.add(cb.lessThanOrEqualTo(root.get("appliedOn"), filter.appliedTo()));
            }
            // Alle Bedingungen mit UND verknüpfen. Keine Bedingung = alle Zeilen.
            return cb.and(conditions.toArray(Predicate[]::new));
        };
    }
}
