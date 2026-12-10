package io.github.davidr582.jobtracker.common;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Stellt eine {@link Clock} als Spring-Bean bereit.
 *
 * <p>Statt überall {@code LocalDate.now()} aufzurufen, lassen sich Services die Uhr
 * injizieren und rufen {@code LocalDate.now(clock)} auf. In Tests übergeben wir
 * dann eine feste Uhr ({@code Clock.fixed(...)}) und bekommen jedes Mal dasselbe
 * Ergebnis, egal an welchem Tag der Test läuft.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
