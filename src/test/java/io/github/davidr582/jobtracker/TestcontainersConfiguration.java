package io.github.davidr582.jobtracker;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Stellt für Tests ein echtes PostgreSQL bereit, in einem Docker-Container.
 *
 * <p>So funktioniert es:
 * <ol>
 *   <li>Spring erzeugt die Bean, Testcontainers startet dabei den Container
 *       (dasselbe Image wie in docker-compose.yml).</li>
 *   <li>{@code @ServiceConnection} liest aus dem Container Adresse, Port, Benutzer und
 *       Passwort und setzt damit die Datenbank-Verbindung der App. Ohne diese
 *       Annotation müssten wir die URL selbst zusammenbauen.</li>
 *   <li>Flyway spielt die Migrationen ein, die Tests laufen gegen dieses Schema.</li>
 *   <li>Am Ende der Testläufe wird der Container automatisch entfernt.</li>
 * </ol>
 *
 * <p>Einbinden per {@code @Import(TestcontainersConfiguration.class)}.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:18-alpine");
    }
}
