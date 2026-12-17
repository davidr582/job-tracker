package io.github.davidr582.jobtracker.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/**
 * Schutz gegen Passwort-Raten: Nach zu vielen Fehlversuchen wird der Login eine Weile
 * gesperrt. Gilt für das Login-Formular und für {@code POST /api/auth/login}.
 *
 * <p><b>Zwei Zähler:</b>
 * <ol>
 *   <li><b>E-Mail + IP</b> (Standard 5 Fehlversuche): jemand rät das Passwort EINES Kontos.
 *       Bewusst nicht nur die E-Mail: Sonst könnte jeder ein fremdes Konto sperren, indem
 *       er absichtlich falsche Passwörter schickt. So trifft die Sperre nur seine IP.</li>
 *   <li><b>Nur IP</b> (Standard 20): jemand probiert ein häufiges Passwort bei VIELEN
 *       Konten ("Password Spraying"). Das bliebe unter dem ersten Zähler.</li>
 * </ol>
 *
 * <p>Ein erfolgreicher Login setzt nur den ersten Zähler zurück. Würde er auch den
 * IP-Zähler löschen, könnte sich ein Angreifer mit einem eigenen Konto zwischendurch
 * anmelden und so beliebig weiter raten.
 *
 * <p>Gesperrt wird VOR der Passwortprüfung. Das spart auch die teure BCrypt-Rechnung,
 * mit der man den Server sonst gezielt auslasten könnte. Unbekannte E-Mails zählen genau
 * wie bekannte, die Sperre verrät also nicht, ob es ein Konto gibt.
 *
 * <p><b>Im Arbeitsspeicher:</b> Die App läuft als eine einzige Instanz, das reicht. Nach
 * einem Neustart sind die Zähler leer, das ist hinnehmbar. Caffeine begrenzt die Zahl
 * der Einträge, damit ausgedachte E-Mails den Speicher nicht füllen können.
 */
@Service
@EnableConfigurationProperties(LoginThrottleProperties.class)
public class LoginAttemptService {

    /** Fehlversuche seit {@code since}; {@code lockedUntil} ist gesetzt, sobald die Grenze erreicht ist. */
    record Attempts(int failures, Instant since, Instant lockedUntil) {
    }

    private final Cache<String, Attempts> attempts;
    private final LoginThrottleProperties properties;
    private final Clock clock;

    public LoginAttemptService(LoginThrottleProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.attempts = Caffeine.newBuilder()
                .maximumSize(50_000)
                // Aufräumen nach echter Zeit; ob eine Sperre noch gilt, entscheidet die Uhr (clock)
                .expireAfterWrite(properties.lockDuration().multipliedBy(2))
                .build();
    }

    /** Wie lange der Login für diese E-Mail von dieser IP noch gesperrt ist, leer wenn nicht. */
    public Optional<Duration> lockedFor(String email, String ip) {
        Instant now = clock.instant();
        Instant until = latest(lockedUntil(accountKey(email, ip), now), lockedUntil(ipKey(ip), now));
        return until == null ? Optional.empty() : Optional.of(Duration.between(now, until));
    }

    public void loginFailed(String email, String ip) {
        Instant now = clock.instant();
        attempts.asMap().compute(accountKey(email, ip), (key, old) -> fail(old, properties.maxFailures(), now));
        attempts.asMap().compute(ipKey(ip), (key, old) -> fail(old, properties.maxFailuresPerIp(), now));
    }

    public void loginSucceeded(String email, String ip) {
        attempts.invalidate(accountKey(email, ip));
    }

    /**
     * Ein Fehlversuch mehr. Liegt der erste Fehlversuch länger als die Sperrdauer zurück,
     * beginnt die Zählung neu: 5 Tippfehler über eine Woche verteilt sperren niemanden.
     */
    private Attempts fail(Attempts old, int max, Instant now) {
        Attempts current = old == null || now.isAfter(old.since().plus(properties.lockDuration()))
                ? new Attempts(0, now, null)
                : old;
        int failures = current.failures() + 1;
        Instant lockedUntil = failures >= max ? now.plus(properties.lockDuration()) : current.lockedUntil();
        return new Attempts(failures, current.since(), lockedUntil);
    }

    private Instant lockedUntil(String key, Instant now) {
        Attempts entry = attempts.getIfPresent(key);
        return entry != null && entry.lockedUntil() != null && now.isBefore(entry.lockedUntil())
                ? entry.lockedUntil()
                : null;
    }

    /** Restzeit in ganzen Minuten, aufgerundet: "noch 14 Min. 10 s" wird zu 15. */
    public static long minutesLeft(Duration locked) {
        return Math.max(1, (locked.toSeconds() + 59) / 60);
    }

    private static Instant latest(Instant a, Instant b) {
        if (a == null) {
            return b;
        }
        return b == null || a.isAfter(b) ? a : b;
    }

    /** Dieselbe Vereinheitlichung wie beim Login: "Anna@Example.com " ist "anna@example.com". */
    private static String accountKey(String email, String ip) {
        String normalized = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        return "account:" + normalized + "|" + ip;
    }

    private static String ipKey(String ip) {
        return "ip:" + ip;
    }
}
