# Bewerbungen automatisch aus Mails: Agent anbinden

Ein Agent (z. B. ein KI-Assistent mit Zugriff auf dein Postfach, oder ein eigenes
Skript) liest Mails zu deinen Bewerbungen und reicht für jede relevante Mail einen
**Vorschlag** ein. Im Job-Tracker siehst du die Vorschläge unter **Aus Mails** und
übernimmst sie mit einem Klick, oder verwirfst sie.

```mermaid
sequenceDiagram
    participant M as Postfach
    participant A as Agent
    participant J as Job-Tracker
    participant D as Du
    A->>M: Mails seit dem letzten Lauf lesen
    A->>J: POST /api/suggestions (API-Token, nur suggestions:write)
    J-->>A: 201 neu / 200 schon bekannt
    D->>J: Seite "Aus Mails" öffnen
    D->>J: Übernehmen oder Verwerfen
```

## Warum so und nicht direkt?

- **Kein Passwort im Agenten.** Der Agent bekommt ein eigenes API-Token. Es darf
  nur Vorschläge einreichen: keine Bewerbungen lesen, ändern oder löschen, kein
  Passwort ändern, keine weiteren Tokens anlegen. Es läuft ab und lässt sich sofort
  widerrufen.
- **Du entscheidest.** Ein Agent kann eine Mail falsch verstehen. Darum ändert er
  nichts direkt; alles landet erst als Vorschlag bei dir ("Human in the Loop").
- **Doppelt einreichen ist harmlos.** Jeder Vorschlag hat die ID der Mail
  (`externalId`). Dieselbe Mail ein zweites Mal ergibt keinen zweiten Vorschlag.
  Der Agent kann also einfach "alle Mails der letzten 7 Tage" schicken.

## 1. Token anlegen

Im Job-Tracker auf **API-Tokens** gehen, Name z. B. "Mail-Agent", Berechtigung
**Vorschläge aus Mails einreichen** (`suggestions:write`), Laufzeit wählen. Das Token
(`jt_...`) wird **nur einmal** angezeigt; gleich an einem sicheren Ort speichern,
z. B. als Secret der Umgebung, in der der Agent läuft. Nie ins Repository.

Optional zusätzlich **Bewerbungen und Firmen lesen** (`applications:read`), wenn der
Agent vorher nachsehen soll, welche Bewerbungen es schon gibt. Nötig ist das nicht:
Die Zuordnung zur passenden Bewerbung macht der Job-Tracker selbst.

## 2. Vorschlag einreichen

```bash
curl -X POST https://jobtracker-david.duckdns.org/api/suggestions \
  -H "Authorization: Bearer $JOBTRACKER_TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
        "externalId": "18c2f0a9b4e5d6c7",
        "receivedAt": "2026-12-09T14:30:00+01:00",
        "subject": "Ihre Bewerbung als Java Developer",
        "mailUrl": "https://mail.google.com/mail/u/0/#all/18c2f0a9b4e5d6c7",
        "companyName": "Nordlicht Software GmbH",
        "position": "Junior Java Developer",
        "status": "REJECTED",
        "summary": "Absage nach dem ersten Gespräch."
      }'
```

| Feld | Pflicht | Bedeutung |
|---|---|---|
| `externalId` | ja | Eindeutige ID der Mail, z. B. Gmail-Message-ID (max. 200 Zeichen) |
| `companyName` | ja | Firma, so wie sie in der Mail steht. "GmbH", Groß-/Kleinschreibung und Umlaute stören den Abgleich nicht |
| `status` | ja | Was die Mail bedeutet: `APPLIED` (Eingangsbestätigung), `SCREENING`, `INTERVIEW` (Einladung), `OFFER`, `REJECTED` (Absage), `WITHDRAWN` |
| `position` | nein | Stellenbezeichnung; nötig, wenn daraus eine neue Bewerbung werden soll (kann man beim Übernehmen nachtragen) |
| `receivedAt` | nein | Eingang der Mail mit Zeitzone. Wird zum Datum des Statuswechsels, damit Verlauf und Statistik stimmen |
| `interviewAt`, `interviewType` | nein | Termin aus einer Einladung (`PHONE`, `VIDEO`, `ON_SITE`, `TECHNICAL`, `OTHER`); wird beim Übernehmen als Interview eingetragen |
| `appliedOn`, `source`, `jobUrl` | nein | wie bei `POST /api/applications` |
| `subject`, `summary`, `mailUrl` | nein | Betreff, kurze Zusammenfassung in eigenen Worten (keine ganze Mail kopieren), Link zur Mail (nur `http(s)`) |

Antworten: **201** neuer Vorschlag, **200** diese Mail war schon da (der alte
Vorschlag bleibt unverändert), **400** ungültige Daten, **401** Token ungültig oder
abgelaufen, **403** Token hat nicht den nötigen Scope. Alle Felder auch in Swagger
unter "Vorschläge aus Mails".

## 3. Übernehmen

Auf der Seite **Aus Mails** steht pro Vorschlag eine Auswahl "Übernehmen in". Die
passendste Bewerbung (gleiche Firma, ähnliche Position, Statuswechsel möglich) ist
vorausgewählt; gibt es keine, steht dort "Neue Bewerbung anlegen".

- **Bestehende Bewerbung:** Der Status wechselt, wenn der Übergang erlaubt ist
  (nach einer Absage gibt es z. B. keine Einladung mehr; dann bleibt der Status und
  nur der Termin wird eingetragen).
- **Neue Bewerbung:** Firma wird gefunden oder angelegt, die Bewerbung bekommt das
  Tag `aus-mail`, Betreff und Zusammenfassung landen in den Notizen.
- **Termin** in der Mail: wird als Interview eingetragen, aber nicht doppelt.

## Hinweise zum Datenschutz

Der Agent schickt nur, was für die Bewerbung nötig ist: Firma, Stelle, Status,
Termin, eine kurze Zusammenfassung. Keine vollständigen Mailtexte, keine Anhänge,
keine Daten anderer Personen. Das Token gehört in ein Secret, nicht in Code oder Chat.

Den Agenten selbst regelmäßig laufen zu lassen (z. B. nachts per Zeitplan) ist
eine spätere, optionale Etappe, siehe [Projektplan](projektplan.md#etappe-10-optional-weitere-wow-features).
