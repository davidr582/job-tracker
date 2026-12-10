#!/bin/sh
# Spielt eine neue App-Version auf dem Server ein.
#
#   Aufruf (macht die CI per SSH):  ops/deploy.sh ghcr.io/davidr582/job-tracker:sha-abc1234
#
# Ablauf:
#   1. Datenbank sichern (falls die neue Version eine Migration mitbringt)
#   2. neues Image holen und App neu starten
#   3. warten, bis die App "healthy" ist
#   4. wenn nicht: automatisch auf die vorherige Version zurück
set -eu

NEW_IMAGE="$1"
cd "$(dirname "$0")/.."
COMPOSE="docker compose -f compose.prod.yaml"

# Die aktuell laufende Version steht in .env (APP_IMAGE=...). Leer beim ersten Deploy.
OLD_IMAGE=$(sed -n 's/^APP_IMAGE=//p' .env)

set_image() {
    sed -i '/^APP_IMAGE=/d' .env
    # Falls die letzte Zeile keinen Zeilenumbruch hat, sonst klebt der neue Eintrag daran
    [ -z "$(tail -c 1 .env)" ] || echo >> .env
    echo "APP_IMAGE=$1" >> .env
}

echo "==> Sicherung vor dem Update"
if $COMPOSE ps --status running --services | grep -qx backup; then
    $COMPOSE exec -T backup sh -c "pg_dump -Fc -f /backups/vor-deploy-$(date +%Y-%m-%d_%H%M).dump"
fi

echo "==> Neue Version: $NEW_IMAGE (bisher: ${OLD_IMAGE:-keine})"
set_image "$NEW_IMAGE"
$COMPOSE pull app

# --wait: compose wartet, bis alle Container "healthy" sind, oder bricht nach 7 Min. ab
# (auf dem kleinsten Gratis-Server braucht die App gut 4 Minuten zum Starten)
if $COMPOSE up -d --remove-orphans --wait --wait-timeout 420; then
    # Falls sich das Caddyfile geändert hat: Caddy liest es ohne Neustart neu ein
    $COMPOSE exec -T caddy caddy reload --config /etc/caddy/Caddyfile
    docker image prune -f > /dev/null   # alte Images löschen, Platz sparen
    echo "==> Fertig: $NEW_IMAGE läuft"
    exit 0
fi

echo "==> FEHLER: neue Version wird nicht healthy. Letzte Logzeilen:" >&2
$COMPOSE logs --tail 40 app >&2
if [ -n "$OLD_IMAGE" ]; then
    echo "==> Zurück auf $OLD_IMAGE" >&2
    set_image "$OLD_IMAGE"
    $COMPOSE up -d --wait --wait-timeout 420
fi
exit 1
