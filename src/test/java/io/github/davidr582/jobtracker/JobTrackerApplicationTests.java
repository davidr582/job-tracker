package io.github.davidr582.jobtracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Startet die komplette Anwendung einmal gegen ein echtes PostgreSQL.
 * Schlägt fehl, wenn z. B. Flyway-Migrationen kaputt sind oder Hibernate
 * Entities und Tabellen nicht zusammenbringt (ddl-auto=validate).
 */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class JobTrackerApplicationTests {

    @Test
    void contextLoads() {
    }
}
