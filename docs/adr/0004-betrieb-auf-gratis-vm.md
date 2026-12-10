# ADR 0004: Betrieb auf einer kostenlosen VM mit Docker Compose und Caddy

- Status: akzeptiert
- Datum: 2026-12-10

## Kontext

Die App soll öffentlich erreichbar sein (Live-Demo für Bewerbungen), und zwar
**dauerhaft ohne laufende Kosten**. Gebraucht werden: App, PostgreSQL, HTTPS,
Backups, automatisches Ausrollen nach jedem Merge.

## Entscheidung

- **Server:** Oracle Cloud "Always Free". Geplant war eine ARM-VM (4 GB RAM), die war
  in keiner Region verfügbar. Es läuft eine **x86-Micro-VM mit 1 GB RAM** (+ 2 GB Swap).
- **Domain:** kostenlose Subdomain von DuckDNS.
- **Stack:** [`compose.prod.yaml`](../../compose.prod.yaml) mit vier Containern:
  PostgreSQL, App (Image aus der GitHub Container Registry), **Caddy** als
  Reverse Proxy mit automatischem HTTPS (Let's Encrypt) und ein Backup-Container
  (täglicher `pg_dump`, alte Sicherungen werden gelöscht).
- **Deployment:** GitHub Actions baut bei jedem Merge nach `main` das Image und
  ruft per SSH [`ops/deploy.sh`](../../ops/deploy.sh) auf: Backup, neue Version
  starten, auf den Health-Check warten, bei Fehlschlag automatisch zurückrollen.

## Verworfene Alternativen

- **PaaS mit Gratis-Stufe** (Render, Railway, Fly.io): bequemer, aber die Gratis-
  Stufen schlafen ein, löschen Datenbanken nach einiger Zeit oder kosten ab einer
  Grenze Geld. Eine dauerhafte Demo war damit nicht sicher kostenlos.
- **Kubernetes**: für einen einzigen Server mit 1 GB RAM viel zu schwer.
- **Nginx + Certbot statt Caddy**: bewährt, aber mehr Konfiguration und ein eigener
  Erneuerungs-Job. Caddy holt und erneuert Zertifikate selbst.
- **Verwaltete Datenbank**: kostet Geld; PostgreSQL im Container mit täglichem
  Backup reicht für eine Demo.

## Folgen

- Gut: 0 € im Monat, echter Betrieb mit HTTPS, Backups und automatischem Rollback.
  Alles ist als Code im Repo (Compose, Caddyfile, Skripte, cloud-init).
- Gut: Lokal lässt sich derselbe Stack mit einem Befehl starten.
- Nachteil: 1 GB RAM ist knapp. Die App braucht nach einem Update 2–4 Minuten zum
  Starten, der Speicher der Container ist begrenzt. Für eine Demo akzeptabel.
- Nachteil: Ein einziger Server ohne Ausfallsicherheit. Fällt er aus, ist die Demo
  weg, bis er neu eingerichtet ist ([deployment.md](../deployment.md) beschreibt das).
- Nachteil: Betriebssystem-Updates und Überwachung liegen beim Betreiber selbst.
