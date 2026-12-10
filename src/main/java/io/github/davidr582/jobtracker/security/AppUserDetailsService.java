package io.github.davidr582.jobtracker.security;

import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.util.Locale;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Lädt beim Login per Formular den Nutzer anhand der E-Mail.
 *
 * <p>Das Passwort prüft Spring Security danach selbst (mit unserem BCrypt-Encoder).
 * Gibt es die E-Mail nicht, rechnet Spring trotzdem einen Hash aus, damit ein
 * Angreifer nicht an der Antwortzeit erkennt, welche E-Mails registriert sind.
 */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserAccountRepository users;

    public AppUserDetailsService(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        return users.findByEmail(email.strip().toLowerCase(Locale.ROOT))
                .map(AppUser::from)
                .orElseThrow(() -> new UsernameNotFoundException("Unbekannte E-Mail"));
    }
}
