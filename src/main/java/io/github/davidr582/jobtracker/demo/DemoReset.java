package io.github.davidr582.jobtracker.demo;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Wann das Demo-Konto zurückgesetzt wird: einmal beim Start der App (damit es nach
 * einem Deployment sofort Daten hat) und jede Nacht.
 *
 * <p>{@code @EnableScheduling} schaltet {@code @Scheduled} ein. Es steht hier und nicht
 * an der Hauptklasse, damit ohne Demo auch kein Zeitplaner läuft.
 *
 * <p>Warum eine eigene Klasse und nicht direkt im {@link DemoDataService}? Ruft eine
 * Methode eine andere Methode DERSELBEN Klasse auf, geht der Aufruf an Springs
 * Transaktions-Proxy vorbei, und {@code @Transactional} hätte keine Wirkung.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@ConditionalOnBooleanProperty("jobtracker.demo.enabled")
public class DemoReset {

    private final DemoDataService demoData;

    public DemoReset(DemoDataService demoData) {
        this.demoData = demoData;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onStartup() {
        demoData.reset();
    }

    /** Cron: Sekunde Minute Stunde Tag Monat Wochentag, Standard "0 0 4 * * *" = täglich 4:00 Uhr deutscher Zeit. */
    @Scheduled(cron = "${jobtracker.demo.reset-cron}", zone = "Europe/Berlin")
    public void nightly() {
        demoData.reset();
    }
}
