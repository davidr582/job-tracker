# Deployment auf einen kostenlosen Server (Oracle Cloud "Always Free")

Diese Anleitung bringt die App einmalig auf einen eigenen Server. Danach geht jeder
Merge nach `main` **automatisch** live: Tests → Image → Deployment.

```
Merge nach main ─► CI: build (Tests) ─► image (amd64 + arm64 nach GHCR) ─► deploy
                                                                       │ SSH
                                                                       ▼
                                   Server: ops/deploy.sh  (Backup → neues Image → healthy?
                                                           sonst automatisch zurück)
```

## Warum Oracle Cloud und DuckDNS?

| | |
|---|---|
| **Kosten** | 0 €. Oracle "Always Free" ist dauerhaft kostenlos, DuckDNS auch. |
| **Leistung** | ARM-Server (Ampere A1), insgesamt bis zu 2 Kerne und 12 GB RAM gratis. Für unseren Stack reicht ein Bruchteil davon. |
| **Passt 1:1** | Ein normaler Linux-Server: unser `compose.prod.yaml` mit Caddy und Backups läuft unverändert. |
| **Adresse** | DuckDNS gibt eine kostenlose Subdomain wie `dein-name.duckdns.org`, Caddy holt dafür das HTTPS-Zertifikat. |

Kostenlose Plattformen wie Render oder Koyeb passen schlechter: Dort sind 512 MB RAM
zu wenig für Java, die App schläft nach Minuten ohne Besucher ein, und die
Gratis-Datenbank verfällt nach kurzer Zeit.

**Die Haken (ehrlich):**

- **Kreditkarte zur Identitätsprüfung.** Oracle reserviert kurz einen kleinen Betrag
  und gibt ihn wieder frei. Solange das Konto ein reines **Free-Tier-Konto** bleibt,
  wird nichts berechnet: Was über die Gratis-Grenzen geht, wird abgeschaltet statt
  abgerechnet. **Niemals auf "Pay As You Go" upgraden**, dann können Kosten entstehen.
- **Anmeldung kann abgelehnt werden** (Oracle prüft streng), und ARM-Server sind in
  manchen Regionen zeitweise ausverkauft ("Out of capacity"). Dann später erneut
  versuchen oder eine andere "Availability Domain" wählen.
- **Untätige Server können zurückgefordert werden**, wenn CPU, Netzwerk *und*
  Arbeitsspeicher 7 Tage lang unter 20 % liegen. Darum wählen wir unten bewusst wenig
  RAM (4 GB): Unser Stack belegt davon rund ein Viertel. Falls der Server trotzdem einmal
  weg ist: Mit dieser Anleitung und einem Backup ist er in 30 Minuten neu aufgebaut.

## Schritt 1: Oracle-Konto anlegen

1. <https://www.oracle.com/cloud/free/> → *Start for free*.
2. **Home Region** gut wählen, sie lässt sich nicht mehr ändern: z. B. *Germany Central
   (Frankfurt)*. Nur in der Home Region gibt es die Gratis-ARM-Server.
3. Kreditkarte zur Prüfung angeben, Konto als **Free Tier** lassen.

## Schritt 2: DuckDNS-Subdomain

1. <https://www.duckdns.org> → mit GitHub anmelden.
2. Eine Subdomain anlegen, z. B. `jobtracker-david` → `jobtracker-david.duckdns.org`.
   Die IP tragen wir in Schritt 6 ein.

## Schritt 3: Zwei SSH-Schlüssel erzeugen (auf deinem PC, PowerShell)

Ein Schlüssel für **dich** (Admin) und einer nur für **GitHub Actions**. Getrennte
Schlüssel heißen: Man kann den der CI jederzeit austauschen, ohne sich selbst
auszusperren.

```powershell
ssh-keygen -t ed25519 -f $HOME\.ssh\oracle_admin -C "admin"
ssh-keygen -t ed25519 -f $HOME\.ssh\jobtracker_deploy -C "github-deploy"
```

Beim ersten Schlüssel eine **Passphrase** vergeben (schützt ihn, falls jemand an deinen
PC kommt). Beim zweiten bei der Passphrase-Frage **zweimal Enter** drücken: Die CI kann
keine Passphrase eintippen.

Dann eine **Kopie** von [`ops/cloud-init.yaml`](../ops/cloud-init.yaml) außerhalb des
Repos anlegen, in der `DEPLOY_PUBLIC_KEY` durch deinen öffentlichen Deploy-Schlüssel
ersetzt ist. Die Vorlage im Repo bleibt allgemein, deine Kopie passt nur zu deinem
Server. Im Projektordner:

```powershell
$vorlage = Get-Content ops\cloud-init.yaml -Raw
$schluessel = (Get-Content $HOME\.ssh\jobtracker_deploy.pub -Raw).Trim()
# WriteAllText schreibt UTF-8 OHNE "BOM". Ein BOM (unsichtbares Zeichen am Dateianfang,
# das z. B. Set-Content in Windows PowerShell 5.1 einfügt) würde cloud-init verwirren.
[IO.File]::WriteAllText("$HOME\Documents\cloud-init.yaml", $vorlage.Replace('DEPLOY_PUBLIC_KEY', $schluessel))
notepad $HOME\Documents\cloud-init.yaml
```

In der Kopie muss eine Zeile `- ssh-ed25519 AAAA... github-deploy` stehen. Die Vorlage
enthält bewusst keine Umlaute oder Pfeile: Oracles Web-Konsole bricht bei solchen
Zeichen mit *"Incorrectly formatted request"* ab.

## Schritt 4: Server anlegen

In der Oracle-Konsole: *Compute → Instances → Create instance*

| Einstellung | Wert |
|---|---|
| Image | **Canonical Ubuntu 24.04** |
| Shape | *Ampere* → **VM.Standard.A1.Flex**, **1 OCPU, 4 GB** |
| Networking | neues VCN mit öffentlichem Subnetz, **Assign a public IPv4 address** |
| SSH keys | *Upload public key*: `$HOME\.ssh\oracle_admin.pub` |
| Advanced options → Management | *Paste cloud-init script*: deine angepasste Kopie aus Schritt 3 |

Achte darauf, dass neben dem Shape **"Always Free-eligible"** steht.

### Wenn alle Availability Domains "Out of capacity" melden

Die Gratis-ARM-Server sind oft ausverkauft. Dann den zweiten Gratis-Typ nehmen:

| Einstellung | Wert |
|---|---|
| Shape | *Change shape* → *Virtual machine* → *Specialty and previous generation* → **VM.Standard.E2.1.Micro** |
| Image | **Canonical Ubuntu 24.04 Minimal**. Erst das Image wechseln, dann den Shape: Ein ARM-Image ("aarch64") passt nicht zu einem AMD-Shape. Unser cloud-init funktioniert mit 22.04 und 24.04, normal und Minimal. |
| Placement | Ist der Shape ausgegraut oder heißt es "nicht kompatibel mit dem Image", liegt es oft an der **Availability Domain**: Den Micro-Server gibt es nicht in jeder. Eine andere AD wählen. |

Der Micro-Server ist klein (1/8 CPU-Kern, 1 GB RAM), reicht aber für die Demo. Lokal
mit denselben Grenzen gemessen:

| | |
|---|---|
| Start der App | 2 bis 4 Minuten (auf dem ARM-Server wenige Sekunden) |
| Anfragen | nach dem Aufwärmen 0,3–0,7 s, die allererste deutlich länger |
| Speicher | App ca. 300 MB, Datenbank ca. 90 MB, dazu 2 GB Swap aus cloud-init als Reserve |

Healthcheck (5 Minuten Schonfrist) und `deploy.sh` (wartet bis zu 7 Minuten) sind
darauf eingestellt. Wird später ein ARM-Server frei, kann man umziehen: neuen Server
nach dieser Anleitung anlegen, Backup einspielen (siehe [`betrieb.md`](betrieb.md#backups)),
DuckDNS auf die neue IP setzen, `DEPLOY_KNOWN_HOSTS` neu setzen.

Hinweis: Auch beim Micro-Server gilt die Regel für untätige Server (CPU und Netzwerk
7 Tage unter 20 %). Oracle kündigt das vorher per E-Mail an. Darum die Backups
regelmäßig auf den eigenen PC holen (siehe unten).

## Schritt 5: Ports 80 und 443 öffnen

Oracle hat eine zweite Firewall vor dem Server (die im Server öffnet cloud-init):

*Instanz → Subnet → Security Lists → Default Security List → Add Ingress Rules*

| Source CIDR | Protocol | Destination Port |
|---|---|---|
| `0.0.0.0/0` | TCP | `80` |
| `0.0.0.0/0` | TCP | `443` |
| `0.0.0.0/0` | UDP | `443` |

Port 22 (SSH) ist schon offen.

## Schritt 6: Domain auf den Server zeigen lassen

Die *Public IP* der Instanz bei DuckDNS bei deiner Subdomain eintragen → *update ip*.
Prüfen (kann ein, zwei Minuten dauern):

```powershell
Resolve-DnsName jobtracker-david.duckdns.org
```

## Schritt 7: Anmelden und Ersteinrichtung prüfen

```powershell
ssh -i $HOME\.ssh\oracle_admin ubuntu@jobtracker-david.duckdns.org
```

Auf dem Server:

```bash
cloud-init status --wait        # wartet, bis die Einrichtung fertig ist → "status: done"
docker --version && docker compose version
ls -ld /opt/job-tracker         # gehört "deploy"
```

## Schritt 8: Secrets auf dem Server ablegen

Die `.env` mit den echten Passwörtern liegt **nur** auf dem Server:

```bash
sudo -iu deploy                 # zum Benutzer "deploy" wechseln
cd /opt/job-tracker
cat > .env <<EOF
DOMAIN=jobtracker-david.duckdns.org
POSTGRES_PASSWORD=$(openssl rand -base64 24 | tr -d '/+=')
JOBTRACKER_JWT_SECRET=$(openssl rand -base64 32)
EOF
chmod 600 .env                  # nur "deploy" darf sie lesen
exit
```

Die Werte werden direkt auf dem Server erzeugt und verlassen ihn nie.

## Schritt 9: GitHub Actions den Zugang geben (auf deinem PC)

```powershell
# privater Deploy-Schlüssel als Secret
Get-Content $HOME\.ssh\jobtracker_deploy -Raw | gh secret set DEPLOY_SSH_KEY

# "Fingerabdruck" des Servers, damit sich die CI nur mit DIESEM Server verbindet.
# Aus deiner eigenen known_hosts (beim ersten "ssh ubuntu@..." mit "yes" bestätigt).
# Hinweis: Das ssh-keyscan von Windows lieferte hier nichts; das aus Git Bash geht auch.
ssh-keygen -F jobtracker-david.duckdns.org -f $HOME\.ssh\known_hosts | Select-String -NotMatch '^#' | ForEach-Object { $_.Line } | gh secret set DEPLOY_KNOWN_HOSTS

# Adresse des Servers (keine geheime Information, darum eine Variable)
gh variable set DEPLOY_HOST --body jobtracker-david.duckdns.org
```

Zur Sicherheit vergleichen, ob der Fingerabdruck wirklich von deinem Server stammt:
`ssh-keyscan ... | ssh-keygen -lf -` auf dem PC muss dasselbe zeigen wie
`ssh-keygen -lf /etc/ssh/ssh_host_ed25519_key.pub` auf dem Server.

## Schritt 10: Erstes Deployment

Den letzten CI-Lauf auf `main` neu starten (vorher wurde `deploy` übersprungen):

```powershell
gh run rerun (gh run list --branch main --limit 1 --json databaseId --jq '.[0].databaseId')
gh run watch
```

Danach im Browser: `https://jobtracker-david.duckdns.org/swagger-ui.html`. Ab jetzt
reicht ein Merge nach `main`. Unter *GitHub → Repository → Deployments* steht, welcher
Commit live ist.

## Backups auf den eigenen PC holen

Die täglichen Sicherungen liegen auf dem Server. Ist der Server weg, sind sie es auch.
Darum ab und zu auf den PC kopieren:

```powershell
scp -i $HOME\.ssh\oracle_admin -r ubuntu@jobtracker-david.duckdns.org:/opt/job-tracker/backups $HOME\job-tracker-backups
```

Wiederherstellen: siehe [`betrieb.md`](betrieb.md#backups).

## Wenn etwas nicht klappt

| Symptom | Ursache / Lösung |
|---|---|
| Oracle: *Incorrectly formatted request* beim Erstellen | Sonderzeichen (Umlaute, Pfeile) oder ein BOM im cloud-init-Skript. Kopie neu erzeugen wie in Schritt 3 |
| `cloud-init status` zeigt `error`, im Log `connection timed out` zu `archive.ubuntu.com` | Der Server hatte beim ersten Start keine öffentliche IP (nachträglich zugewiesen) und kam nicht ins Internet. Fehlende Pakete nachinstallieren: `sudo apt-get update && sudo apt-get install -y docker.io docker-compose-v2 fail2ban && sudo systemctl enable --now docker`, danach `sudo reboot`. Alles andere (Benutzer, Firewall, SSH-Härtung) hat cloud-init trotzdem erledigt. |
| Browser: Verbindung abgelehnt | Schritt 5 (Security List) oder `sudo iptables -L INPUT` (Regeln für 80/443?) |
| Zertifikatsfehler | DNS zeigt noch nicht auf den Server (Schritt 6); `docker compose -f compose.prod.yaml logs caddy` |
| CI-Job `deploy`: *Host key verification failed* | `DEPLOY_KNOWN_HOSTS` neu setzen (Schritt 9), z. B. nach Neuaufbau des Servers |
| CI-Job `deploy`: *Permission denied (publickey)* | öffentlicher Deploy-Schlüssel fehlt in `/home/deploy/.ssh/authorized_keys` |
| App startet nicht | `sudo -iu deploy` → `cd /opt/job-tracker` → `docker compose -f compose.prod.yaml logs app` |
