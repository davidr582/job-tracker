package io.github.davidr582.jobtracker;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Ersetzt in Tests die echte Uhr: "heute" ist immer der 10.12.2026, 10:00 UTC.
 *
 * <p>Eine eigene, öffentliche Klasse, damit mehrere Testklassen sie mit
 * {@code @Import} nutzen können. Gleiche Konfiguration = Spring verwendet den schon
 * gestarteten Anwendungskontext wieder (schneller).
 */
@TestConfiguration
public class FixedClockTestConfig {

    @Bean
    @Primary
    Clock fixedClock() {
        return Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);
    }
}
