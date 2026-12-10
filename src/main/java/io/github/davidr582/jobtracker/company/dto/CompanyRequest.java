package io.github.davidr582.jobtracker.company.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.URL;

/**
 * Daten zum Anlegen (POST) und Ersetzen (PUT) einer Firma.
 * Beide Fälle brauchen dieselben Felder, deshalb nur ein DTO.
 *
 * @param version nur bei PUT: die Version, die der Client zuletzt gelesen hat.
 *                Weicht sie ab, antwortet die API mit 409 statt zu überschreiben.
 *                Fehlt sie, wird nicht geprüft.
 */
public record CompanyRequest(
        @NotBlank @Size(max = 255) String name,
        @URL @Size(max = 2048) String website,
        @Size(max = 255) String location,
        Long version
) {
}
