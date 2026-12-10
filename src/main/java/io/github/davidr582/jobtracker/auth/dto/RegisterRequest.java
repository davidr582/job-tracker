package io.github.davidr582.jobtracker.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Eingabe für {@code POST /api/auth/register}.
 *
 * <p>Mindestens 8 Zeichen sind eine einfache, verbreitete Untergrenze. Die
 * Obergrenze von 64 Zeichen schützt BCrypt, das ohnehin nur die ersten 72 Byte
 * eines Passworts berücksichtigt (siehe AuthService).
 */
public record RegisterRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(min = 8, max = 64) String password
) {
}
