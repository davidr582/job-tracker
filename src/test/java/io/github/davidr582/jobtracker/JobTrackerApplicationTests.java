package io.github.davidr582.jobtracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * Startet die komplette Anwendung einmal im Profil "test".
 * Schlägt fehl, wenn z. B. Flyway-Migrationen kaputt sind oder Hibernate
 * Entities und Tabellen nicht zusammenbringt (ddl-auto=validate).
 */
@SpringBootTest
@ActiveProfiles("test")
class JobTrackerApplicationTests {

    @Test
    void contextLoads() {
    }
}
