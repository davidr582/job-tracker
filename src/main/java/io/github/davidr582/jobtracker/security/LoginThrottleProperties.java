package io.github.davidr582.jobtracker.security;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Einstellungen für den Schutz gegen Passwort-Raten ({@link LoginAttemptService}),
 * z. B. {@code jobtracker.login.max-failures=5}.
 *
 * @param maxFailures      Fehlversuche für dieselbe E-Mail von derselben IP, bis gesperrt wird
 * @param maxFailuresPerIp Fehlversuche einer IP über alle E-Mails hinweg (gegen "Password Spraying":
 *                         ein häufiges Passwort bei vielen Konten durchprobieren)
 * @param lockDuration     wie lange eine Sperre dauert; so lange zählen auch die Fehlversuche
 */
@ConfigurationProperties(prefix = "jobtracker.login")
public record LoginThrottleProperties(
        @DefaultValue("5") int maxFailures,
        @DefaultValue("20") int maxFailuresPerIp,
        @DefaultValue("15m") Duration lockDuration
) {
}
