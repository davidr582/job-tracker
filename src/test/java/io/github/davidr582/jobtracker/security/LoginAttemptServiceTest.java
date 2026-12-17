package io.github.davidr582.jobtracker.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Die Regeln des Schutzes gegen Passwort-Raten, mit einer Uhr, die der Test vorstellt. */
class LoginAttemptServiceTest {

    private static final String ANNA = "anna@example.com";
    private static final String IP = "203.0.113.7";

    /** Eine Uhr, die nur weiterläuft, wenn der Test es sagt. */
    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-12-10T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final TestClock clock = new TestClock();
    private final LoginAttemptService service =
            new LoginAttemptService(new LoginThrottleProperties(5, 20, Duration.ofMinutes(15)), clock);

    private void fail(String email, String ip, int times) {
        for (int i = 0; i < times; i++) {
            service.loginFailed(email, ip);
        }
    }

    @Test
    void fourFailuresAreFine_theFifthLocksFor15Minutes() {
        fail(ANNA, IP, 4);
        assertThat(service.lockedFor(ANNA, IP)).isEmpty();

        fail(ANNA, IP, 1);
        assertThat(service.lockedFor(ANNA, IP)).contains(Duration.ofMinutes(15));

        clock.advance(Duration.ofMinutes(10));
        assertThat(service.lockedFor(ANNA, IP)).contains(Duration.ofMinutes(5));
        clock.advance(Duration.ofMinutes(5));
        assertThat(service.lockedFor(ANNA, IP)).isEmpty();
    }

    @Test
    void theLockIsPerEmailAndIp_soNobodyCanLockSomeoneElseOut() {
        fail(ANNA, IP, 5);

        assertThat(service.lockedFor(ANNA, "198.51.100.1")).isEmpty();      // Anna von zu Hause
        assertThat(service.lockedFor("ben@example.com", IP)).isEmpty();     // anderes Konto, gleiche IP
        assertThat(service.lockedFor("  ANNA@Example.com ", IP)).isPresent(); // Schreibweise egal
    }

    @Test
    void failuresSpreadOverTime_doNotAddUp() {
        fail(ANNA, IP, 4);
        clock.advance(Duration.ofMinutes(16));   // die alten 4 zählen nicht mehr
        fail(ANNA, IP, 4);

        assertThat(service.lockedFor(ANNA, IP)).isEmpty();
    }

    @Test
    void success_resetsTheAccountCounter() {
        fail(ANNA, IP, 4);
        service.loginSucceeded(ANNA, IP);
        fail(ANNA, IP, 4);

        assertThat(service.lockedFor(ANNA, IP)).isEmpty();
    }

    @Test
    void manyAccountsFromOneIp_lockTheIp_andOwnSuccessDoesNotHelp() {
        // "Password Spraying": je 2 Versuche bei 10 Konten bleibt unter der Grenze pro Konto
        for (int i = 0; i < 10; i++) {
            fail("opfer" + i + "@example.com", IP, 2);
            // ... dazwischen mit dem eigenen Konto anmelden setzt den IP-Zähler NICHT zurück
            service.loginSucceeded("angreifer@example.com", IP);
        }

        assertThat(service.lockedFor("noch-jemand@example.com", IP)).contains(Duration.ofMinutes(15));
        assertThat(service.lockedFor(ANNA, "198.51.100.1")).isEmpty();
    }

    @Test
    void minutesLeft_roundsUp() {
        assertThat(LoginAttemptService.minutesLeft(Duration.ofMinutes(15))).isEqualTo(15);
        assertThat(LoginAttemptService.minutesLeft(Duration.ofSeconds(14 * 60 + 10))).isEqualTo(15);
        assertThat(LoginAttemptService.minutesLeft(Duration.ofSeconds(5))).isEqualTo(1);
    }
}
