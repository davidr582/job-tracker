package io.github.davidr582.jobtracker.auth.dto;

import jakarta.validation.constraints.NotBlank;

/** Eingabe für {@code POST /api/auth/login}. Bewusst ohne Längenregeln, siehe AuthService. */
public record LoginRequest(
        @NotBlank String email,
        @NotBlank String password
) {
}
