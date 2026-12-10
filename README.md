# Job-Tracker

[![CI](https://github.com/davidr582/job-tracker/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/davidr582/job-tracker/actions/workflows/ci.yml)

Eine Web-Anwendung mit REST-API zum Verwalten der eigenen Bewerbungen,
gebaut mit Java und Spring Boot.

> 🚧 Projekt im Aufbau – aktuell: **Etappe 7 (Weboberfläche)**

**Live-Demo:** <https://jobtracker-david.duckdns.org>: auf der Login-Seite
**"Demo ausprobieren"** klicken (gemeinsames Demo-Konto mit Beispieldaten, wird jede
Nacht zurückgesetzt) oder ein eigenes Konto registrieren.
Die API dazu: <https://jobtracker-david.duckdns.org/swagger-ui.html>.
(Läuft auf einem kostenlosen Mini-Server, die erste Anfrage nach einem Update kann
einige Sekunden dauern.)

## Lokal starten

Voraussetzungen: JDK 25 und Docker.

```bash
docker compose up -d          # PostgreSQL (Port 5432) und Adminer (Port 8081) starten
./mvnw spring-boot:run        # App im Profil "dev" starten (Windows: mvnw.cmd spring-boot:run)
```

Beim ersten Start legt Flyway das Schema an und lädt Demo-Daten. Die Weboberfläche
läuft dann unter <http://localhost:8080> (Knopf "Demo ausprobieren" oder eines der
Konten unten).

Die API-Endpunkte brauchen fast alle ein Token. Demo-Konten (nur im Profil `dev`):

| E-Mail | Passwort | Rolle |
|---|---|---|
| `demo@example.com` | `demo1234` | USER, besitzt die Demo-Daten |
| `admin@example.com` | `admin1234` | ADMIN |

`POST /api/auth/login` liefert ein JWT, das bei jeder weiteren Anfrage als
`Authorization: Bearer <token>` mitgeschickt wird. In Swagger UI: Login ausführen,
Token kopieren, oben rechts auf *Authorize* klicken.

| Was | Wo |
|---|---|
| Weboberfläche | http://localhost:8080 |
| API | http://localhost:8080/api/applications, http://localhost:8080/api/companies |
| API-Dokumentation (Swagger UI) | http://localhost:8080/swagger-ui.html |
| Datenbank-Oberfläche (Adminer) | http://localhost:8081 (System: PostgreSQL, Server: `postgres`, Benutzer/Passwort/DB: `jobtracker`) |
| Beispiel-Requests | zuerst [`http/auth.http`](http/auth.http) (Login), dann [`http/applications.http`](http/applications.http), [`http/companies.http`](http/companies.http) |

Datenbank zurücksetzen (alle Daten löschen): `docker compose down -v`

Außerhalb der Profile `dev` und `test` startet die App nur mit diesen Umgebungsvariablen:

| Variable | Bedeutung |
|---|---|
| `JOBTRACKER_JWT_SECRET` | Schlüssel zum Signieren der Tokens, Base64, mindestens 32 Byte (z. B. `openssl rand -base64 32`) |
| `JOBTRACKER_CORS_ALLOWED_ORIGINS` | optional: Adresse(n) des Frontends, kommagetrennt |
| `JOBTRACKER_DEMO_ENABLED` | optional: Demo-Konto ein/aus (im Profil `prod` standardmäßig `true`) |

## Mit Docker betreiben

Der komplette Stack (PostgreSQL, App, Caddy mit automatischem HTTPS, tägliche Backups)
startet mit einem Befehl:

```bash
cp .env.example .env                              # Werte eintragen
docker compose -f compose.prod.yaml up -d --build
```

Das fertige Image baut die CI bei jedem Push auf `main`: `ghcr.io/davidr582/job-tracker`.
Aktualisieren, Logs (JSON), Monitoring über Actuator, Backups und Wiederherstellung:
siehe [`docs/betrieb.md`](docs/betrieb.md).

Jeder Merge nach `main` wird automatisch auf den Server ausgerollt (Backup vorher,
automatisches Zurückrollen, wenn die neue Version nicht startet). Server einrichten,
kostenlos auf Oracle Cloud "Always Free": siehe [`docs/deployment.md`](docs/deployment.md).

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
| Web | `@WebMvcTest`, MockMvcTester, spring-security-test | Statuscodes, JSON, Validierung, Fehlerformat |
| Datenbank | `@DataJpaTest`, Testcontainers | Filter-Abfragen, Constraints, N+1-Schutz (gezählte SQL-Statements), Statistik-Abfragen, Optimistic Locking |
| Integration | `@SpringBootTest` | kompletter Ablauf mit echten JWTs, 401/403, CORS, zwei Nutzer ohne gegenseitigen Zugriff |
| Weboberfläche | `@SpringBootTest`, MockMvcTester | Login per Formular, CSRF, Content-Security-Policy, htmx-Fragmente, Formulare mit Fehlern, HTML-Maskierung, Demo-Konto |

## Weboberfläche

| Seite | Was |
|---|---|
| `/board` | Kanban-Board: eine Spalte pro Status, Karten per Auswahlliste verschieben |
| `/applications/{id}` | Bewerbung mit Verlauf und Interviews; anlegen und bearbeiten unter `/applications/new` bzw. `.../edit` |
| `/companies` | Firmen mit ihren Bewerbungen und Ansprechpartnern |
| `/stats` | Kennzahlen und Diagramme (pro Woche, pro Status, Erfolg nach Quelle) |
| `/suggestions` | **Aus Mails**: Vorschläge eines Agenten prüfen und mit einem Klick übernehmen |
| `/settings/tokens` | Persönliche API-Tokens anlegen und widerrufen |

Die Seiten rendert der Server mit **Thymeleaf**. **htmx** tauscht an einzelnen Stellen
(Statuswechsel auf dem Board, Interviews) nur einen Ausschnitt der Seite aus, ohne
selbst geschriebenes Frontend-JavaScript. Alles funktioniert auch ohne JavaScript, dann
eben mit Neuladen der Seite. Styling mit **Pico CSS**, Diagramme mit **Chart.js**;
alle Bibliotheken kommen als WebJars aus dem eigenen Server, nicht von einem CDN.

Sicherheit: Login per Formular mit Session-Cookie und CSRF-Schutz (die API bleibt
zustandslos mit JWT oder API-Token), eine strenge Content-Security-Policy ohne Inline-Skripte, und
dieselben Services wie die API, also auch hier nur die eigenen Daten.

## API im Überblick

| Methode | Pfad | Beschreibung |
|---|---|---|
| POST | `/api/auth/register` | Konto anlegen (ohne Token) |
| POST | `/api/auth/login` | Einloggen, liefert JWT (ohne Token) |
| GET | `/api/auth/me` | Eigenes Konto |
| GET | `/api/admin/users` | Alle Konten (nur ADMIN) |
| GET | `/api/applications` | Liste mit Filtern (`status`, `companyId`, `appliedFrom`, `appliedTo`, `source`, `tag`) und Paging (`page`, `size`, `sort`) |
| GET / PUT / DELETE | `/api/applications/{id}` | Bewerbung lesen, ersetzen, löschen |
| POST | `/api/applications` | Bewerbung anlegen |
| PATCH | `/api/applications/{id}/status` | Status wechseln (verbotene Übergänge → 409) |
| GET | `/api/applications/{id}/history` | Statusverlauf |
| GET / POST | `/api/applications/{id}/interviews` | Interviews einer Bewerbung |
| GET / PUT / DELETE | `/api/applications/{id}/interviews/{interviewId}` | Interview lesen, ändern, löschen |
| GET / POST | `/api/companies` | Firmen auflisten, anlegen |
| GET / PUT / DELETE | `/api/companies/{id}` | Firma lesen, ersetzen, löschen (nur ohne Bewerbungen) |
| GET | `/api/companies/{id}/applications` | Bewerbungen einer Firma |
| GET / POST | `/api/companies/{id}/contacts` | Ansprechpartner einer Firma |
| GET / PUT / DELETE | `/api/companies/{id}/contacts/{contactId}` | Ansprechpartner lesen, ändern, löschen |
| GET | `/api/tags` | Eigene Tags mit Anzahl |
| GET | `/api/stats?weeks=12` | Statistik: pro Status, Antwortquote, pro Woche, Tage bis Rückmeldung, Erfolg nach Quelle |
| POST | `/api/suggestions` | Vorschlag aus einer Mail einreichen (idempotent über `externalId`) |
| GET | `/api/suggestions`, `/api/suggestions/{id}` | Vorschläge lesen |

Jeder Nutzer sieht nur seine eigenen Firmen und Bewerbungen. Fremde IDs ergeben 404.

**Zwei Ausweise:** Ein JWT aus `/api/auth/login` (gilt eine Stunde, darf alles) oder ein
persönliches API-Token `jt_...` aus der Weboberfläche. Ein API-Token hat nur Scopes:
`suggestions:write` erlaubt nur `POST /api/suggestions`, `applications:read` nur das
Lesen von Bewerbungen und Firmen; alles andere ergibt 403. So kann ein Agent Mails
auswerten, ohne das Passwort zu kennen: [docs/mail-agent.md](docs/mail-agent.md).

Änderungen sind gegen gleichzeitiges Überschreiben geschützt (Optimistic Locking): Jede Antwort
enthält eine `version`. Wer sie beim Ändern mitschickt und inzwischen veraltet ist, bekommt 409.

Erlaubte Statusübergänge: siehe [`ApplicationStatus.java`](src/main/java/io/github/davidr582/jobtracker/application/ApplicationStatus.java).

## Tech-Stack

- Java 25 und Spring Boot 4
- Spring Security (JWT und API-Tokens mit Scopes für die API, Formular-Login mit Session für die Weboberfläche, BCrypt)
- Thymeleaf, htmx, Pico CSS, Chart.js
- PostgreSQL und Flyway
- JUnit 5, Mockito, Testcontainers
- Docker (Multi-Stage), Caddy, GitHub Actions, GitHub Container Registry
- Actuator und Micrometer (Health, Prometheus-Metriken)

## Roadmap

- [ ] Etappe 0: Vorbereitung
- [x] Etappe 1: REST-API-Grundgerüst
- [x] Etappe 2: Datenbank & Geschäftslogik
- [x] Etappe 3: Tests, CI & API-Doku
- [x] Etappe 4: Benutzer & Sicherheit
- [x] Etappe 5: Domäne erweitern & Statistik
- [x] Etappe 6: Docker & Deployment
- [x] Etappe 7: Frontend
- [x] Etappe 8: Automatik: API-Tokens & Vorschläge aus Mails
- [ ] Etappe 9: Feinschliff & Präsentation
- [ ] Etappe 10 (optional): weitere Wow-Features
