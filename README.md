# Job-Tracker

[![CI](https://github.com/davidr582/job-tracker/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/davidr582/job-tracker/actions/workflows/ci.yml)

Eine REST-API (später mit Web-Oberfläche) zum Verwalten der eigenen Bewerbungen,
gebaut mit Java und Spring Boot.

> 🚧 Projekt im Aufbau – aktuell: **Etappe 3 (Tests, CI & API-Doku)**

## Lokal starten

Voraussetzungen: JDK 25 und Docker.

```bash
docker compose up -d          # PostgreSQL (Port 5432) und Adminer (Port 8081) starten
./mvnw spring-boot:run        # App im Profil "dev" starten (Windows: mvnw.cmd spring-boot:run)
```

Beim ersten Start legt Flyway das Schema an und lädt Demo-Daten.

| Was | Wo |
|---|---|
| API | http://localhost:8080/api/applications, http://localhost:8080/api/companies |
| API-Dokumentation (Swagger UI) | http://localhost:8080/swagger-ui.html |
| Datenbank-Oberfläche (Adminer) | http://localhost:8081 (System: PostgreSQL, Server: `postgres`, Benutzer/Passwort/DB: `jobtracker`) |
| Beispiel-Requests | [`http/applications.http`](http/applications.http), [`http/companies.http`](http/companies.http) |

Datenbank zurücksetzen (alle Daten löschen): `docker compose down -v`

## Tests

```bash
./mvnw verify                 # alle Tests + Abdeckungsprüfung (Docker muss laufen)
```

Die Tests laufen gegen ein echtes PostgreSQL, das [Testcontainers](https://testcontainers.com)
automatisch in Docker startet. Der Abdeckungsbericht liegt danach unter
`target/site/jacoco/index.html`, der Build schlägt unter 80 % Zeilenabdeckung fehl.

| Ebene | Werkzeug | Was wird geprüft |
|---|---|---|
| Unit | JUnit 5, AssertJ | Statusregeln (alle 64 Übergänge), Entity-Logik |
| Service | Mockito | Geschäftslogik ohne Datenbank |
| Web | `@WebMvcTest`, MockMvcTester | Statuscodes, JSON, Validierung, Fehlerformat |
| Datenbank | `@DataJpaTest`, Testcontainers | Filter-Abfragen, Constraints, N+1-Schutz |
| Integration | `@SpringBootTest` | kompletter Ablauf durch alle Schichten |

## API im Überblick

| Methode | Pfad | Beschreibung |
|---|---|---|
| GET | `/api/applications` | Liste mit Filtern (`status`, `companyId`, `appliedFrom`, `appliedTo`) und Paging (`page`, `size`, `sort`) |
| GET / PUT / DELETE | `/api/applications/{id}` | Bewerbung lesen, ersetzen, löschen |
| POST | `/api/applications` | Bewerbung anlegen |
| PATCH | `/api/applications/{id}/status` | Status wechseln (verbotene Übergänge → 409) |
| GET / POST | `/api/companies` | Firmen auflisten, anlegen |
| GET / PUT / DELETE | `/api/companies/{id}` | Firma lesen, ersetzen, löschen (nur ohne Bewerbungen) |
| GET | `/api/companies/{id}/applications` | Bewerbungen einer Firma |

Erlaubte Statusübergänge: siehe [`ApplicationStatus.java`](src/main/java/io/github/davidr582/jobtracker/application/ApplicationStatus.java).

## Geplanter Tech-Stack

- Java 25 und Spring Boot 4
- PostgreSQL und Flyway
- JUnit 5, Mockito, Testcontainers
- Docker und GitHub Actions

## Roadmap

- [ ] Etappe 0: Vorbereitung
- [x] Etappe 1: REST-API-Grundgerüst
- [x] Etappe 2: Datenbank & Geschäftslogik
- [x] Etappe 3: Tests, CI & API-Doku
- [ ] Etappe 4: Benutzer & Sicherheit
- [ ] Etappe 5: Domäne erweitern & Statistik
- [ ] Etappe 6: Docker & Deployment
- [ ] Etappe 7: Frontend
- [ ] Etappe 8: Wow-Features
- [ ] Etappe 9: Feinschliff & Präsentation
