# Betrieb

Wie die App als Docker-Stack läuft, wie man sie aktualisiert, sichert und überwacht.

## Überblick

```
Internet ──443/80──► Caddy ──► app:8080 ──► postgres:5432
                     (HTTPS)   (Spring Boot)  (Daten im Volume "pgdata")
                                              ▲
                                    backup ───┘ (täglich pg_dump nach ./backups)
```

Alles steht in [`compose.prod.yaml`](../compose.prod.yaml). Von außen offen sind nur
die Ports 80 und 443 von Caddy. App und Datenbank sind nur im internen Docker-Netz
erreichbar.

| Datei | Zweck |
|---|---|
| [`Dockerfile`](../Dockerfile) | baut das App-Image (Multi-Stage, JRE, kein root) |
| [`compose.prod.yaml`](../compose.prod.yaml) | der komplette Stack |
| [`Caddyfile`](../Caddyfile) | HTTPS (Let's Encrypt) und Weiterleitung an die App |
| [`ops/backup.sh`](../ops/backup.sh) | tägliche Sicherung |
| [`.env.example`](../.env.example) | Vorlage für die Konfiguration (`.env`, nie committen) |

## Lokal ausprobieren

```bash
cp .env.example .env        # DOMAIN=localhost setzen, Passwort und Secret erzeugen
docker compose -f compose.prod.yaml up -d --build
docker compose -f compose.prod.yaml ps          # app und postgres "healthy"?
curl -k https://localhost/actuator/health        # {"status":"UP",...}
```

`-k`, weil Caddy für `localhost` ein Zertifikat seiner eigenen Test-CA ausstellt, dem
der Rechner nicht vertraut. Im Profil `prod` gibt es **keine** Demo-Konten: erst
registrieren. Aufräumen: `docker compose -f compose.prod.yaml down -v` (löscht auch die Daten).

Die Entwicklungsumgebung ([`docker-compose.yml`](../docker-compose.yml)) läuft davon
getrennt weiter.

## Image

Die CI baut nach jedem grünen Build auf `main` das Image und lädt es hoch:

- `ghcr.io/davidr582/job-tracker:latest` – der neueste Stand von `main`
- `ghcr.io/davidr582/job-tracker:sha-<voller Commit-Hash>` – genau ein Commit (für Rollbacks)

Beide Images gibt es für amd64 (Intel/AMD) und arm64 (ARM, z. B. Oracle-Gratis-Server);
Docker nimmt automatisch das passende.

Welche Version läuft, zeigt `GET /actuator/info` (`app.revision` = Git-Commit).

## Aktualisieren und zurückrollen

```bash
docker compose -f compose.prod.yaml pull app     # neues Image holen
docker compose -f compose.prod.yaml up -d app    # App neu starten
```

Flyway spielt neue Migrationen beim Start automatisch ein. Zurückrollen: in `.env`
`APP_IMAGE=ghcr.io/davidr582/job-tracker:sha-<alter Commit-Hash>` setzen und `up -d app`.
Mit dem automatischen Deployment (siehe [`deployment.md`](deployment.md)) passiert das
Zurückrollen von selbst, wenn die neue Version nicht healthy wird.
Achtung: Migrationen werden dabei **nicht** rückgängig gemacht. Darum Migrationen
immer so schreiben, dass auch die vorherige App-Version mit dem neuen Schema läuft
(z. B. Spalten erst hinzufügen, erst ein Release später entfernen).

## Logs

Die App schreibt im Profil `prod` jede Zeile als JSON (Format ECS):

```bash
docker compose -f compose.prod.yaml logs -f app
# nur Fehler:
docker compose -f compose.prod.yaml logs app --no-log-prefix | jq 'select(.log.level=="ERROR")'
```

Caddy loggt jeden Zugriff ebenfalls als JSON (`logs caddy`).

## Monitoring

| Endpunkt | Wer | Inhalt |
|---|---|---|
| `/actuator/health` | alle | `UP`/`DOWN` (Admins sehen zusätzlich DB und Speicherplatz) |
| `/actuator/health/liveness`, `/readiness` | alle | lebt der Prozess? nimmt er Anfragen an? |
| `/actuator/info` | alle | Version, Git-Commit, Java-Version |
| `/actuator/metrics`, `/actuator/prometheus` | nur ADMIN | Anfragen, Antwortzeiten, Speicher, DB-Pool |

Docker prüft `/actuator/health/liveness` alle 30 Sekunden (`docker ps` → `healthy`).

## Demo-Konto

Im Profil `prod` ist das Demo-Konto eingeschaltet (Knopf "Demo ausprobieren" auf der
Login-Seite). Die App setzt es beim Start und jede Nacht um 4:00 Uhr deutscher Zeit
zurück. Im Log steht dann:

```
Demo-Konto zurückgesetzt (… Bewerbungen gelöscht, Beispieldaten neu angelegt)
```

Alle Besucher teilen sich das Konto. Steht dort etwas Unpassendes, hilft ein Neustart
der App (`docker compose -f compose.prod.yaml restart app`), dann ist es sofort wieder
im Ausgangszustand. Abschalten: `JOBTRACKER_DEMO_ENABLED=false` in `.env`, dann
`docker compose -f compose.prod.yaml up -d`.

## Backups

Der Dienst `backup` sichert die Datenbank einmal am Tag nach `./backups`
(`jobtracker-JJJJ-MM-TT_HHMM.dump`) und löscht Sicherungen nach `BACKUP_KEEP_DAYS`
Tagen (Standard 14).

**Wichtig:** Liegen die Sicherungen nur auf demselben Server, sind sie mit ihm weg.
Den Ordner `backups/` regelmäßig woanders hin kopieren (z. B. `rsync` auf eine
Storage Box oder den eigenen Rechner).

Sofort sichern:

```bash
docker compose -f compose.prod.yaml exec backup sh -c 'pg_dump -Fc -f /backups/manuell.dump'
```

Wiederherstellen (überschreibt die aktuelle Datenbank!):

```bash
docker compose -f compose.prod.yaml stop app
docker compose -f compose.prod.yaml exec backup sh -c \
  'pg_restore --clean --if-exists --no-owner -d jobtracker /backups/jobtracker-2026-12-10_1200.dump'
docker compose -f compose.prod.yaml start app
```

Ob eine Sicherung brauchbar ist, prüft man am besten, indem man sie in eine leere
Datenbank einspielt:

```bash
docker compose -f compose.prod.yaml exec backup sh -c \
  'createdb restoretest && pg_restore --no-owner -d restoretest /backups/<datei>.dump \
   && psql -d restoretest -c "select count(*) from user_account" && dropdb restoretest'
```
