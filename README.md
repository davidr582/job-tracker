# Job-Tracker

[![CI](https://github.com/davidr582/job-tracker/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/davidr582/job-tracker/actions/workflows/ci.yml)
![Java 25](https://img.shields.io/badge/Java-25-blue)
![Spring Boot 4](https://img.shields.io/badge/Spring%20Boot-4-6db33f)
![Coverage](https://img.shields.io/badge/Testabdeckung-%3E95%25-brightgreen)

Eine Web-Anwendung mit REST-API, mit der ich meine eigenen Bewerbungen verwalte:
Kanban-Board, Statusverlauf, Interviews, Statistik. Ein KI-Agent liest nachts mein
Postfach und schlägt Statuswechsel vor, die ich mit einem Klick übernehme.
Gebaut mit Java 25 und Spring Boot 4, getestet gegen echtes PostgreSQL und
automatisch ausgerollt auf einen kostenlosen Cloud-Server.

**Live-Demo: <https://jobtracker-david.duckdns.org>.** Auf der Login-Seite
**"Demo ausprobieren"** klicken. Das gemeinsame Demo-Konto hat Beispieldaten und wird
jede Nacht zurückgesetzt. API-Doku: [Swagger UI](https://jobtracker-david.duckdns.org/swagger-ui.html).
(Kostenloser Mini-Server: Nach einem Update kann der erste Aufruf ein paar Minuten dauern.)

| Kanban-Board | Vorschläge aus Mails |
|---|---|
| ![Kanban-Board mit einer Spalte pro Status](docs/images/board.png) | ![Seite "Aus Mails" mit einem Vorschlag zum Übernehmen](docs/images/suggestions.png) |
| **Bewerbung mit Verlauf und Interviews** | **Statistik** |
| ![Detailseite einer Bewerbung](docs/images/detail.png) | ![Kennzahlen und Diagramme](docs/images/stats.png) |

## Was die App kann

- **Bewerbungen und Firmen verwalten:** Status-Workflow mit erlaubten Übergängen
  (Merkliste → Beworben → … → Angebot), Verlauf jedes Statuswechsels, Interviews,
  Aktivitäten (Anrufe, Mails, Nachfragen, Notizen), Ansprechpartner, Tags, Filter und Paging.
- **Kanban-Board und Statistik:** Karten per Drag & Drop verschieben, versehentliche Wechsel
  rückgängig machen, Hinweis „Nachfassen?“ nach 4 Wochen ohne Bewegung. Dazu Bewerbungen
  pro Woche, Antwortquote, Tage bis zur Rückmeldung, Erfolg nach Quelle.
- **Mehrere Nutzer:** Registrierung, Login, Rollen. Jeder sieht nur seine eigenen Daten,
  fremde IDs ergeben 404. Nach 5 falschen Passwörtern ist der Login 15 Minuten gesperrt
  ([ADR 0005](docs/adr/0005-login-sperre-pro-email-und-ip.md)).
- **Vorschläge aus Mails:** Ein Agent liest das Postfach und reicht Vorschläge über
  ein eingeschränktes API-Token ein. Übernommen wird erst nach Bestätigung
  ([Anleitung](docs/mail-agent.md), [Begründung](docs/adr/0003-agent-macht-nur-vorschlaege.md)).
- **Zwei Zugänge:** Weboberfläche im Browser und REST-API für Programme, beide auf
  denselben Services.

## Architektur

```mermaid
flowchart LR
    browser["Browser"]
    client["Programme<br/>(Swagger UI, curl)"]
    agent["Mail-Agent<br/>(nächtlich)"]
    gmail[("Gmail")]

    subgraph server["Oracle Cloud VM (Always Free)"]
        caddy["Caddy<br/>HTTPS"]
        subgraph app["Spring Boot App"]
            web["Web-Kette<br/>Thymeleaf + htmx<br/>Session + CSRF"]
            api["API-Kette<br/>REST + OpenAPI<br/>JWT / API-Token"]
            services["Services<br/>Geschäftsregeln"]
        end
        db[("PostgreSQL<br/>Flyway")]
        backup["Backup<br/>täglich"]
    end

    gh["GitHub Actions<br/>Test, Image, Deploy"]

    browser --> caddy
    client --> caddy
    gmail -- "Mails" --> agent
    agent -- "POST /api/suggestions" --> caddy
    caddy --> web
    caddy --> api
    web --> services
    api --> services
    services --> db
    backup --> db
    gh -- "Deploy per SSH" --> server
```

Der Code ist nach Fachthemen gegliedert, nicht nach technischen Schichten:
`application/`, `company/`, `interview/`, `contact/`, `stats/`, `suggestion/`,
`token/`, `auth/`, `user/`, `security/`, `web/`, `demo/`, `common/`. Jedes Paket
enthält Entity, Repository, Service, Controller und DTOs seines Themas.

Wichtige Entscheidungen mit Begründung und verworfenen Alternativen stehen als
[Architecture Decision Records](docs/adr/README.md) im Repo:

1. [Zwei Sicherheitsketten: Session für die Weboberfläche, Tokens für die API](docs/adr/0001-zwei-sicherheitsketten.md)
2. [Weboberfläche serverseitig mit Thymeleaf und htmx statt Single-Page-App](docs/adr/0002-server-rendering-mit-htmx.md)
3. [Der Mail-Agent macht nur Vorschläge, ein Mensch entscheidet](docs/adr/0003-agent-macht-nur-vorschlaege.md)
4. [Betrieb auf einer kostenlosen VM mit Docker Compose und Caddy](docs/adr/0004-betrieb-auf-gratis-vm.md)
5. [Login-Sperre pro E-Mail und IP, im Arbeitsspeicher](docs/adr/0005-login-sperre-pro-email-und-ip.md)

## Tech-Stack und warum

| Bereich | Technik | Warum |
|---|---|---|
| Sprache, Framework | Java 25 (LTS), Spring Boot 4 | Aktuelle LTS-Version; Records, Pattern Matching. Spring ist im Java-Umfeld Standard. |
| Datenbank | PostgreSQL 18, Flyway, Spring Data JPA | Constraints und native Statistik-Abfragen in SQL; jede Schemaänderung ist eine versionierte Migration. |
| Sicherheit | Spring Security 7: JWT, API-Tokens mit Scopes, Formular-Login, BCrypt | Passendes Verfahren je Client, siehe [ADR 0001](docs/adr/0001-zwei-sicherheitsketten.md). |
| Weboberfläche | Thymeleaf, htmx, Pico CSS, Chart.js (als WebJars) | Ein Build, eine Sprache, strenge CSP, siehe [ADR 0002](docs/adr/0002-server-rendering-mit-htmx.md). |
| API-Doku | springdoc-openapi (Swagger UI) | Die Doku wird aus dem Code erzeugt und kann nicht veralten. |
| Tests | JUnit 5, AssertJ, Mockito, Testcontainers, Playwright, JaCoCo | Tests gegen ein echtes PostgreSQL statt H2, Browser-Tests in echtem Chromium; der Build schlägt unter 80 % Abdeckung fehl. |
| Betrieb | Docker (Multi-Stage), Docker Compose, Caddy, GitHub Actions, GHCR | 0 € im Monat, HTTPS automatisch, Deploy mit Rollback, siehe [ADR 0004](docs/adr/0004-betrieb-auf-gratis-vm.md). |
| Beobachtbarkeit | Actuator, Micrometer (Prometheus), JSON-Logs | Health-Check fürs Deployment, Metriken und durchsuchbare Logs. |

## Lokal starten

Voraussetzungen: JDK 25 und Docker.

```bash
docker compose up -d          # PostgreSQL (Port 5432) und Adminer (Port 8081) starten
./mvnw spring-boot:run        # App im Profil "dev" starten (Windows: mvnw.cmd spring-boot:run)
```

Beim ersten Start legt Flyway das Schema an und lädt Beispieldaten. Die Weboberfläche
läuft dann unter <http://localhost:8080>: Knopf "Demo ausprobieren" oder eines der
Konten unten.

| Was | Wo |
|---|---|
| Weboberfläche | http://localhost:8080 |
| API-Dokumentation (Swagger UI) | http://localhost:8080/swagger-ui.html |
| Datenbank-Oberfläche (Adminer) | http://localhost:8081 (System: PostgreSQL, Server: `postgres`, Benutzer/Passwort/DB: `jobtracker`) |
| Beispiel-Requests | zuerst [`http/auth.http`](http/auth.http) (Login), dann die anderen Dateien in [`http/`](http/) |

Konten im Profil `dev`:

| E-Mail | Passwort | Rolle |
|---|---|---|
| `demo@example.com` | `demo1234` | USER, besitzt die Beispieldaten |
| `admin@example.com` | `admin1234` | ADMIN |

Für die API: `POST /api/auth/login` liefert ein JWT, das bei jeder weiteren Anfrage als
`Authorization: Bearer <token>` mitgeschickt wird. In Swagger UI: Login ausführen,
Token kopieren, oben rechts auf *Authorize* klicken.

Datenbank zurücksetzen (alle Daten löschen): `docker compose down -v`

## Tests

```bash
./mvnw verify                          # alle Tests + Abdeckungsprüfung (Docker muss laufen)
./mvnw verify -DexcludedGroups=browser # dasselbe ohne Browser-Tests
```

Über 280 Tests laufen gegen ein echtes PostgreSQL, das [Testcontainers](https://testcontainers.com)
automatisch in Docker startet. Die Zeilenabdeckung liegt über 95 %; der Bericht liegt danach unter
`target/site/jacoco/index.html`. Der Compiler läuft mit allen Warnungen (`-Xlint:all`),
der Build ist warnungsfrei.

**Browser-Tests** ([`BoardBrowserTest`](src/test/java/io/github/davidr582/jobtracker/browser/BoardBrowserTest.java)):
[Playwright](https://playwright.dev/java/) steuert einen echten Chromium gegen die laufende App,
z. B. Drag & Drop auf dem Board mit Rückgängig, verbotene Ziele und die Sicherheitsabfrage.
Jeder Test prüft zusätzlich, dass die Browser-Konsole fehlerfrei bleibt (fängt z. B. von der
Content-Security-Policy blockierte Skripte). Schlägt einer in der CI fehl, hängt sie eine
Aufzeichnung an, die man auf [trace.playwright.dev](https://trace.playwright.dev) Schritt für Schritt ansieht.

| Ebene | Werkzeug | Was wird geprüft |
|---|---|---|
| Unit | JUnit 5, AssertJ | Statusregeln (alle 64 Übergänge), Entity-Logik, Namensabgleich für Vorschläge |
| Service | Mockito | Geschäftslogik ohne Datenbank |
| Web | `@WebMvcTest`, MockMvcTester, spring-security-test | Statuscodes, JSON, Validierung, Fehlerformat |
| Datenbank | `@DataJpaTest`, Testcontainers | Filter-Abfragen, Constraints, N+1-Schutz (gezählte SQL-Statements), Statistik-Abfragen, Optimistic Locking |
| Integration | `@SpringBootTest` | kompletter Ablauf mit echten JWTs und API-Tokens, 401/403 je Scope, CORS, zwei Nutzer ohne gegenseitigen Zugriff |
| Weboberfläche | `@SpringBootTest`, MockMvcTester | Login per Formular, CSRF, Content-Security-Policy, htmx-Fragmente, Formulare mit Fehlern, HTML-Maskierung, Demo-Konto |

Die CI (GitHub Actions) führt bei jedem Pull Request `mvnw verify` aus; `main` ist
geschützt und nimmt nur grüne Pull Requests an.

## Betrieb

Der komplette Stack (PostgreSQL, App, Caddy mit automatischem HTTPS, tägliche Backups)
startet mit einem Befehl:

```bash
cp .env.example .env                              # Werte eintragen
docker compose -f compose.prod.yaml up -d --build
```

Jeder Merge nach `main` baut das Image (`ghcr.io/davidr582/job-tracker`) und rollt es
automatisch aus: Backup vorher, Warten auf den Health-Check, automatisches Zurückrollen,
wenn die neue Version nicht startet.

- Server einrichten (Oracle Cloud "Always Free", DuckDNS): [`docs/deployment.md`](docs/deployment.md)
- Aktualisieren, Logs, Monitoring, Backups und Wiederherstellung: [`docs/betrieb.md`](docs/betrieb.md)
- Mail-Agent einrichten: [`docs/mail-agent.md`](docs/mail-agent.md)

Außerhalb der Profile `dev` und `test` startet die App nur mit diesen Umgebungsvariablen:

| Variable | Bedeutung |
|---|---|
| `JOBTRACKER_JWT_SECRET` | Schlüssel zum Signieren der Tokens, Base64, mindestens 32 Byte (z. B. `openssl rand -base64 32`) |
| `JOBTRACKER_CORS_ALLOWED_ORIGINS` | optional: Adresse(n) des Frontends, kommagetrennt |
| `JOBTRACKER_DEMO_ENABLED` | optional: Demo-Konto ein/aus (im Profil `prod` standardmäßig `true`) |

## Weboberfläche

| Seite | Was |
|---|---|
| `/board` | Kanban-Board: eine Spalte pro Status, Karten per Auswahlliste verschieben |
| `/applications/{id}` | Bewerbung mit Verlauf, Aktivitäten und Interviews; anlegen und bearbeiten unter `/applications/new` bzw. `.../edit` |
| `/companies` | Firmen mit ihren Bewerbungen und Ansprechpartnern |
| `/stats` | Kennzahlen und Diagramme (pro Woche, pro Status, Erfolg nach Quelle) |
| `/suggestions` | **Aus Mails**: Vorschläge des Agenten prüfen und mit einem Klick übernehmen |
| `/settings/tokens` | Persönliche API-Tokens anlegen und widerrufen |

Alles funktioniert auch ohne JavaScript; htmx tauscht nur an einzelnen Stellen
(Statuswechsel auf dem Board, Interviews) einen Ausschnitt der Seite aus. Login per
Formular mit Session-Cookie, CSRF-Schutz und Sperre nach zu vielen Fehlversuchen, strenge Content-Security-Policy ohne
Inline-Skripte, alle Bibliotheken vom eigenen Server statt von einem CDN.

## API im Überblick

<details>
<summary>Alle Endpunkte</summary>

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
| POST | `/api/applications/{id}/status/undo` | Letzten Statuswechsel rückgängig machen |
| GET | `/api/applications/{id}/history` | Statusverlauf |
| GET / POST | `/api/applications/{id}/activities` | Aktivitäten einer Bewerbung (neueste zuerst) |
| DELETE | `/api/applications/{id}/activities/{activityId}` | Aktivität löschen |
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

</details>

**Zwei Ausweise:** Ein JWT aus `/api/auth/login` (gilt eine Stunde, darf alles) oder ein
persönliches API-Token `jt_...` aus der Weboberfläche. Ein API-Token hat nur Scopes:
`suggestions:write` erlaubt nur `POST /api/suggestions`, `applications:read` nur das
Lesen von Bewerbungen und Firmen; alles andere ergibt 403.

Fehler kommen einheitlich als `application/problem+json` (RFC 9457). Änderungen sind gegen
gleichzeitiges Überschreiben geschützt (Optimistic Locking): Wer beim Ändern eine
veraltete `version` mitschickt, bekommt 409. Erlaubte Statusübergänge: siehe
[`ApplicationStatus.java`](src/main/java/io/github/davidr582/jobtracker/application/ApplicationStatus.java).

## Learnings

Was ich beim Bauen gelernt habe, oft auf dem harten Weg:

- **Tests gegen die echte Datenbank lohnen sich.** Anfangs liefen die Tests gegen H2.
  Das verhält sich in Details anders als PostgreSQL (Typen, Constraints, native Abfragen).
  Mit Testcontainers testet die CI genau das, was später läuft.
- **Spring Security ist mächtig, aber voller Fallen.** Ein als Bean registrierter
  `AuthenticationProvider` für die API-Tokens hätte unbemerkt den Formular-Login der
  Weboberfläche ersetzt. Seitdem gibt es für jede Ausweisart Tests, die 401/403 prüfen.
- **Migrationen sind unveränderlich.** Eine schon ausgeführte Flyway-Migration nachträglich
  zu ändern, führt zu einem Prüfsummenfehler. Änderungen gehören in eine neue Migration.
- **"Kostenlos" hat Grenzen.** Die geplante ARM-VM mit 4 GB war bei Oracle nirgends
  verfügbar, es wurde eine Micro-VM mit 1 GB. Das hieß: Speicher der Container begrenzen,
  Swap einrichten, längere Startzeiten im Deployment einplanen.
- **Einem KI-Agenten vertraut man nicht blind.** Der Mail-Agent hat anfangs nur die erste
  Seite der Suchergebnisse gelesen und Bewerbungen übersehen. Später hat die Vorschlagsseite
  eine zweite Bewerbung bei derselben Firma der falschen Bewerbung zugeordnet. Weil der
  Agent nur Vorschläge macht, war beides sichtbar und harmlos. Der Prompt und die
  Vorauswahl wurden danach verbessert.
- **Kleine Schritte mit Pull Requests.** Jede Etappe als eigener Branch mit grüner CI;
  `main` ist geschützt. Das hat mehrmals Fehler abgefangen, bevor sie live gingen.

## Roadmap

Der vollständige Plan mit allen Aufgaben: [`docs/projektplan.md`](docs/projektplan.md).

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
