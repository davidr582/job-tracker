# Job-Tracker

Eine REST-API (später mit Web-Oberfläche) zum Verwalten der eigenen Bewerbungen,
gebaut mit Java und Spring Boot.

> 🚧 Projekt im Aufbau – aktuell: **Etappe 1 (REST-API-Grundgerüst)**

## Lokal starten

Voraussetzung: JDK 25.

```bash
./mvnw spring-boot:run        # Windows: mvnw.cmd spring-boot:run
```

Die API läuft dann unter `http://localhost:8080/api/applications`.
Beispiel-Requests liegen in [`http/applications.http`](http/applications.http).

## Geplanter Tech-Stack

- Java 25 und Spring Boot 4
- PostgreSQL und Flyway
- JUnit 5, Mockito, Testcontainers
- Docker und GitHub Actions

## Roadmap

- [ ] Etappe 0: Vorbereitung
- [x] Etappe 1: REST-API-Grundgerüst
- [ ] Etappe 2: Datenbank & Geschäftslogik
- [ ] Etappe 3: Tests, CI & API-Doku
- [ ] Etappe 4: Benutzer & Sicherheit
- [ ] Etappe 5: Domäne erweitern & Statistik
- [ ] Etappe 6: Docker & Deployment
- [ ] Etappe 7: Frontend
- [ ] Etappe 8: Wow-Features
- [ ] Etappe 9: Feinschliff & Präsentation
