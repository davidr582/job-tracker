package io.github.davidr582.jobtracker.security;

import io.github.davidr582.jobtracker.user.UserAccount;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * Der angemeldete Nutzer der Weboberfläche, so wie Spring Security ihn kennt.
 *
 * <p>Spring Security arbeitet mit dem Interface {@link UserDetails} (Name, Passwort-Hash,
 * Rollen). Wir brauchen zusätzlich die {@code id}, denn alle Services fragen nach der
 * {@code ownerId}. Ein Controller bekommt den Nutzer mit
 * {@code @AuthenticationPrincipal AppUser user}.
 *
 * <p>Bewusst ein eigener, kleiner Record statt der Entity {@link UserAccount}: Die
 * Session lebt lange und wird eventuell gespeichert. Eine Entity hinge an der
 * Datenbank-Sitzung und enthielte mehr als nötig.
 */
public record AppUser(Long id, String email, String passwordHash, String role) implements UserDetails {

    public static AppUser from(UserAccount account) {
        return new AppUser(account.getId(), account.getEmail(), account.getPasswordHash(), account.getRole().name());
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    /** Nicht ausgeben: Sonst stünde der Passwort-Hash in Logs, falls jemand den Nutzer loggt. */
    @Override
    public String toString() {
        return "AppUser[id=%d, email=%s, role=%s]".formatted(id, email, role);
    }
}
