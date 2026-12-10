package io.github.davidr582.jobtracker.user.dto;

import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import java.time.Instant;

/** Öffentliche Sicht auf ein Benutzerkonto. Der Passwort-Hash fehlt hier natürlich. */
public record UserResponse(Long id, String email, Role role, Instant createdAt) {

    public static UserResponse from(UserAccount user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole(), user.getCreatedAt());
    }
}
