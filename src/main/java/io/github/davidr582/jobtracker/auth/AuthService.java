package io.github.davidr582.jobtracker.auth;

import io.github.davidr582.jobtracker.auth.dto.LoginRequest;
import io.github.davidr582.jobtracker.auth.dto.RegisterRequest;
import io.github.davidr582.jobtracker.auth.dto.TokenResponse;
import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.common.TooManyRequestsException;
import io.github.davidr582.jobtracker.security.LoginAttemptService;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import io.github.davidr582.jobtracker.user.dto.UserResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registrieren, Anmelden und "Wer bin ich?". */
@Service
@Transactional(readOnly = true)
public class AuthService {

    /** BCrypt verarbeitet höchstens 72 Byte. Alles danach würde still ignoriert. */
    static final int BCRYPT_MAX_BYTES = 72;

    static final String INVALID_CREDENTIALS = "E-Mail oder Passwort ist falsch.";

    private final UserAccountRepository users;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LoginAttemptService loginAttempts;

    /**
     * Ein Hash, gegen den wir prüfen, wenn es die E-Mail gar nicht gibt (siehe login).
     * Er wird einmal beim Start berechnet, mit denselben Einstellungen wie echte Hashes.
     */
    private final String dummyHash;

    public AuthService(UserAccountRepository users, PasswordEncoder passwordEncoder, TokenService tokenService,
                       LoginAttemptService loginAttempts) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.loginAttempts = loginAttempts;
        this.dummyHash = passwordEncoder.encode("dummy-password-for-timing");
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        // Länge in BYTES, nicht in Zeichen: "ä" oder ein Emoji brauchen in UTF-8
        // mehrere Byte. 64 Emojis wären über 72 Byte, und BCrypt würde den Rest
        // einfach abschneiden. Dann würde auch ein "falsches" Passwort passen.
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES) {
            throw new BadRequestException(
                    "Das Passwort ist zu lang (höchstens %d Byte, Umlaute und Emojis zählen mehrfach)."
                            .formatted(BCRYPT_MAX_BYTES));
        }
        if (users.existsByEmail(email)) {
            throw new ConflictException("Für die E-Mail '%s' gibt es schon ein Konto.".formatted(email));
        }
        // Wer sich selbst registriert, ist immer USER. Admins legt man nur direkt
        // in der Datenbank an. Sonst könnte sich jeder selbst zum Admin machen.
        UserAccount user = users.save(new UserAccount(email, passwordEncoder.encode(request.password()), Role.USER));
        return UserResponse.from(user);
    }

    /**
     * Prüft die Zugangsdaten und stellt bei Erfolg ein Token aus.
     *
     * <p>Zwei Sicherheitsdetails:
     * <ol>
     *   <li>Dieselbe Fehlermeldung für "E-Mail unbekannt" und "Passwort falsch".
     *       Sonst könnte ein Angreifer herausfinden, welche E-Mails registriert sind.</li>
     *   <li>Auch bei unbekannter E-Mail rechnen wir einen BCrypt-Vergleich (gegen den
     *       Dummy-Hash). Sonst wäre die Antwort dort spürbar schneller (ca. 1 ms statt
     *       100 ms), und die Zeit würde dasselbe verraten ("Timing-Angriff").</li>
     * </ol>
     *
     * <p>Davor prüft der {@link LoginAttemptService}, ob wegen zu vieler Fehlversuche
     * gesperrt ist (dann 429 statt 401, ohne das Passwort anzusehen).
     *
     * @param clientIp Adresse des Aufrufers; hinter Caddy die echte, nicht die des Proxys
     *                 ({@code server.forward-headers-strategy=native})
     */
    public TokenResponse login(LoginRequest request, String clientIp) {
        Optional<Duration> locked = loginAttempts.lockedFor(request.email(), clientIp);
        if (locked.isPresent()) {
            throw new TooManyRequestsException(lockedMessage(locked.get()), locked.get());
        }
        UserAccount user = users.findByEmail(normalize(request.email())).orElse(null);
        String hash = user != null ? user.getPasswordHash() : dummyHash;
        boolean matches = passwordEncoder.matches(request.password(), hash);
        if (user == null || !matches) {
            loginAttempts.loginFailed(request.email(), clientIp);
            throw new BadCredentialsException(INVALID_CREDENTIALS);
        }
        loginAttempts.loginSucceeded(request.email(), clientIp);
        return tokenService.issueToken(user);
    }

    static String lockedMessage(Duration locked) {
        return "Zu viele Fehlversuche. Bitte in %d Minuten erneut versuchen."
                .formatted(LoginAttemptService.minutesLeft(locked));
    }

    public UserResponse me(Long userId) {
        return users.findById(userId)
                .map(UserResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Benutzer", userId));
    }

    /** "  Anna@Example.COM " und "anna@example.com" sollen dasselbe Konto sein. */
    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
