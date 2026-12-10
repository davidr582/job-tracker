package io.github.davidr582.jobtracker.contact.dto;

import io.github.davidr582.jobtracker.contact.Contact;
import java.time.Instant;

public record ContactResponse(
        Long id,
        Long companyId,
        String name,
        String role,
        String email,
        String phone,
        String notes,
        Instant createdAt,
        Instant updatedAt,
        Long version
) {

    public static ContactResponse from(Contact contact) {
        return new ContactResponse(
                contact.getId(),
                contact.getCompany().getId(),
                contact.getName(),
                contact.getRole(),
                contact.getEmail(),
                contact.getPhone(),
                contact.getNotes(),
                contact.getCreatedAt(),
                contact.getUpdatedAt(),
                contact.getVersion());
    }
}
