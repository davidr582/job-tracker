package io.github.davidr582.jobtracker.company.dto;

import io.github.davidr582.jobtracker.company.Company;
import java.time.Instant;

public record CompanyResponse(
        Long id,
        String name,
        String website,
        String location,
        Instant createdAt,
        Instant updatedAt,
        Long version
) {

    /** Statische "Fabrikmethode": eine kurze Alternative zu einer eigenen Mapper-Klasse. */
    public static CompanyResponse from(Company company) {
        return new CompanyResponse(
                company.getId(),
                company.getName(),
                company.getWebsite(),
                company.getLocation(),
                company.getCreatedAt(),
                company.getUpdatedAt(),
                company.getVersion());
    }
}
