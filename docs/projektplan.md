# Projektplan: Job-Tracker (Spring Boot)

Annahme: etwa 8–10 Stunden pro Woche, Gesamtdauer rund 4 Monate.
Ab Etappe 4 kann das Projekt in Bewerbungen genannt werden.

| # | Etappe | Dauer | Ergebnis |
|---|--------|-------|----------|
| 0 | Vorbereitung | 1 Woche | Werkzeuge eingerichtet, Java-Grundlagen aufgefrischt |
| 1 | REST-API-Grundgerüst | 1 Woche | CRUD für Bewerbungen |
| 2 | Datenbank & Geschäftslogik | 2 Wochen | PostgreSQL, Firmen, Statusregeln, Filter |
| 3 | Tests, CI & API-Doku | 1–2 Wochen | Automatisierte Tests, GitHub Actions, Swagger |
| 4 | Benutzer & Sicherheit | 2 Wochen | Registrierung, Login, Daten pro Nutzer |
| 5 | Domäne erweitern & Statistik | 2 Wochen | Historie, Interviews, Kontakte, Statistiken |
| 6 | Docker & Deployment | 1–2 Wochen | Läuft live im Internet |
| 7 | Frontend | 2 Wochen | Bedienbare Web-Oberfläche |
| 8 | Automatik: API-Tokens & Vorschläge aus Mails | 2 Wochen | Agent trägt Bewerbungen aus Mails ein, Mensch bestätigt |
| 9 | Feinschliff & Präsentation | 1 Woche | Portfolio-reif |
| 10 | Optional: weitere Wow-Features | offen | nach Lust und Zeit |

**Arbeitsweise:** Feature-Branches, Merge per Pull Request, Commit-Nachrichten nach
Conventional Commits (`feat:`, `fix:`, `test:`, `docs:`, `chore:`).

## Etappe 0: Vorbereitung

- [x] IntelliJ IDEA, JDK (LTS), Docker Desktop, Git installieren
- [x] GitHub-Repo `job-tracker` anlegen, `.gitignore` für Maven/IntelliJ
- [x] Java-Features üben: Records, Streams, Optional, switch mit Pattern Matching, Sealed Interfaces
- [ ] 3–5 Aufgaben von Advent of Code in Java lösen
- [x] GitHub Projects (Kanban-Board) anlegen, jede Etappe als Issue eintragen

## Etappe 1: REST-API-Grundgerüst

- [x] Projekt über start.spring.io: Java, Maven, Spring Web, Spring Data JPA, Validation, H2, DevTools
- [x] Paketstruktur nach Feature (`application/`, `company/`, `common/`)
- [x] Entity `JobApplication` (Position, Firma als String, Status, URL, Datum, Notizen)
- [x] Enum `ApplicationStatus`: WISHLIST, APPLIED, SCREENING, INTERVIEW, OFFER, ACCEPTED, REJECTED, WITHDRAWN
- [x] DTOs als Records: `CreateApplicationRequest`, `UpdateApplicationRequest`, `ApplicationResponse`
- [x] Mapping Entity ↔ DTO (manuell)
- [x] Controller, Service, Repository mit CRUD-Endpunkten
- [x] Validierung mit `@Valid`, `@NotBlank`, `@PastOrPresent`
- [x] `GlobalExceptionHandler` mit `@RestControllerAdvice`, Fehler als ProblemDetail (RFC 9457)
- [x] `.http`-Datei mit Beispiel-Requests

Fertig, wenn: alle CRUD-Endpunkte funktionieren, ungültige Eingaben 400 und unbekannte IDs 404 liefern.

## Etappe 2: Datenbank & Geschäftslogik

- [x] `docker-compose.yml` mit PostgreSQL
- [x] Flyway, Schema über `V1__init.sql`, Hibernate `ddl-auto=validate`
- [x] Spring-Profile `dev` und `test`
- [x] Entity `Company`, n:1 von `JobApplication` zu `Company`
- [x] Firmen-Endpunkte inkl. `GET /api/companies/{id}/applications`
- [x] Erlaubte Statusübergänge, verbotene liefern 409 Conflict
- [x] `PATCH /api/applications/{id}/status`
- [x] Filter (Status, Firma, Zeitraum), Paging/Sortierung mit `Pageable`
- [x] Audit-Felder `createdAt`, `updatedAt`
- [x] Demo-Daten per Flyway nur im dev-Profil

## Etappe 3: Tests, CI & API-Doku

- [x] Unit-Tests Statuslogik (JUnit 5, AssertJ, parametrisiert)
- [x] Service-Tests mit Mockito
- [x] Controller-Tests mit `@WebMvcTest` und MockMvc
- [x] Repository-Tests mit `@DataJpaTest` und Testcontainers
- [x] Integrationstest mit `@SpringBootTest`
- [x] JaCoCo, Ziel > 80 % in der Geschäftslogik
- [x] GitHub Actions: `mvn verify` bei Push und PR, Build-Badge in README
- [x] springdoc-openapi / Swagger-UI
- [x] Branch Protection: roter Test blockiert Merge

## Etappe 4: Benutzer & Sicherheit

- [x] Entity `User` (E-Mail, Passwort-Hash, Rolle) + Migration
- [x] `POST /api/auth/register`, `POST /api/auth/login`, BCrypt
- [x] Spring Security zustandslos mit JWT (OAuth2 Resource Server)
- [x] Daten pro Nutzer, fremde Daten → 404
- [x] Rolle ADMIN mit Admin-Endpunkt
- [x] CORS
- [x] Security-Tests (401 ohne Token, kein Zugriff auf fremde Daten)

## Etappe 5: Domäne erweitern & Statistik

- [x] `StatusChange` (Historie), `Interview`, `Contact`, Tags
- [x] `GET /api/stats` (pro Status, Antwortquote, pro Woche, Dauer bis Rückmeldung, Erfolg nach Quelle)
- [x] Effiziente Abfragen (JPQL/Native/Projektionen)
- [x] Optimistic Locking (`@Version`)
- [x] Tests

## Etappe 6: Docker & Deployment

- [x] Multi-Stage-Dockerfile oder Buildpacks
- [x] Compose für kompletten Stack, Konfiguration über Umgebungsvariablen
- [x] Actuator (Health, Metriken)
- [x] Hosting (Oracle Cloud Always Free + DuckDNS, kostenlos), HTTPS mit Caddy
- [x] CI: Image bauen, nach GHCR pushen, automatisch deployen
- [x] `pg_dump`-Backup, JSON-Logs

## Etappe 7: Frontend (Thymeleaf + htmx)

- [x] Login/Registrierung, Kanban-Board, Detailansicht, Formulare
- [x] Statistik-Seite mit Chart.js, Styling mit Pico CSS oder Tailwind
- [x] Demo-Account mit Beispieldaten

## Etappe 8: Automatik: API-Tokens & Vorschläge aus Mails

Ziel: Ein Agent liest das Postfach und trägt Bewerbungen und Statuswechsel ein,
ohne das Passwort zu kennen und ohne etwas ungefragt zu ändern
(Anleitung: [mail-agent.md](mail-agent.md)).

- [x] Persönliche API-Tokens: eingeschränkte Scopes, Ablaufdatum, widerrufbar,
      nur als Hash gespeichert, Verwaltung nur in der Weboberfläche
- [x] `POST /api/suggestions`: Vorschläge einreichen, idempotent über die Mail-ID
- [x] Seite "Aus Mails": passende Bewerbung vorausgewählt, Übernehmen mit einem Klick,
      Termine als Interviews, Zähler in der Navigation, Beispiele im Demo-Konto

## Etappe 9: Feinschliff & Präsentation

- [x] README als Visitenkarte (Demo-Link, Screenshots, Mermaid-Diagramm, Tech-Stack-Begründung, Startanleitung, Learnings)
- [x] Warnungen beheben: Compiler mit `-Xlint:all`, Build-Log warnungsfrei
      (SonarCloud/Checkstyle bewusst weggelassen: Compiler-Warnungen, Abdeckungs-Gate
      und Code-Review in Pull Requests reichen für ein Ein-Personen-Projekt)
- [x] ADRs in [`docs/adr/`](adr/README.md)
- [ ] Repo anpinnen, Profil-README

## Etappe 10: Optional: weitere Wow-Features

Keine Pflicht. Jedes Feature ist für sich abgeschlossen, Reihenfolge nach Lust.

- [x] Agent regelmäßig laufen lassen (z. B. nächtlich per Zeitplan), der die
      Vorschläge über die API aus Etappe 8 einreicht (läuft seit 10.12.2026 jede Nacht um 3 Uhr)
- [ ] Domain Events / Änderungsprotokoll ("Was hat der Agent wann geändert?")
- [ ] Erinnerungen per `@Scheduled` und Mail (Mailpit), z. B. "seit 14 Tagen keine Antwort"
- [ ] Kalender-Export (.ics) der Interviews
- [ ] KI-Import von Stellenanzeigen mit Spring AI
- [ ] Redis-Caching mit Messung
- [ ] Virtual Threads + Lasttest

## Etappe 11: Alltag & Absicherung

Ausgewählt aus einer Ideensammlung. Jeder Punkt ist ein eigener PR, Issue #24.

- [x] Überfällig-Markierung: seit 4 Wochen nichts passiert → Hinweis „Nachfassen?“
- [x] Browser-Tests in der CI (Playwright): Board mit Drag & Drop und Rückgängig, Login, Anlegen
- [x] Aktivitäten-Verlauf: datierte Einträge je Bewerbung (Anruf, Mail, Notiz …)
- [x] Schutz gegen Passwort-Raten: Login nach mehreren Fehlversuchen vorübergehend sperren
