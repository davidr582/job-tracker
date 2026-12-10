#!/bin/sh
# Tägliche Datenbank-Sicherung mit pg_dump.
#
# Läuft im Container "backup" (siehe compose.prod.yaml). Die Verbindungsdaten
# kommen aus den Umgebungsvariablen PGHOST, PGUSER, PGPASSWORD, PGDATABASE,
# die pg_dump von selbst liest.
#
# Format "-Fc" (custom): komprimiert, und pg_restore kann daraus auch einzelne
# Tabellen wiederherstellen. Wiederherstellen: siehe docs/betrieb.md.
set -eu

KEEP_DAYS="${BACKUP_KEEP_DAYS:-14}"

while true; do
    file="/backups/jobtracker-$(date +%Y-%m-%d_%H%M).dump"
    # Erst in eine .tmp-Datei schreiben und dann umbenennen: So liegt nie eine
    # halbfertige Sicherung mit gültigem Namen herum, falls pg_dump abbricht.
    if pg_dump -Fc -f "$file.tmp"; then
        mv "$file.tmp" "$file"
        echo "Backup erstellt: $file ($(du -h "$file" | cut -f1))"
    else
        rm -f "$file.tmp"
        echo "FEHLER: Backup fehlgeschlagen" >&2
    fi
    # Sicherungen älter als KEEP_DAYS Tage löschen
    find /backups -name 'jobtracker-*.dump' -mtime +"$KEEP_DAYS" -delete
    sleep 86400   # 24 Stunden
done
