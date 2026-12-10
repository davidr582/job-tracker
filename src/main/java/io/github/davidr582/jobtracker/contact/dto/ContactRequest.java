package io.github.davidr582.jobtracker.contact.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Daten zum Anlegen (POST) und Ersetzen (PUT) eines Kontakts.
 *
 * @param phone   nur Ziffern, Leerzeichen und + ( ) / -, z. B. "+49 341 123456"
 * @param version nur bei PUT: Optimistic Locking
 */
public record ContactRequest(
        @NotBlank @Size(max = 255) String name,
        @Size(max = 255) String role,
        @Email @Size(max = 255) String email,
        @Size(max = 50) @Pattern(regexp = "[0-9+()/ -]*", message = "darf nur Ziffern, Leerzeichen und + ( ) / - enthalten")
        String phone,
        @Size(max = 5000) String notes,
        Long version
) {
}
