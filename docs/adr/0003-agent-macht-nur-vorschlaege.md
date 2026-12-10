# ADR 0003: Der Mail-Agent macht nur Vorschläge, ein Mensch entscheidet

- Status: akzeptiert
- Datum: 2026-12-10

## Kontext

Absagen, Einladungen und Eingangsbestätigungen kommen per Mail. Sie von Hand
einzutragen ist lästig, also soll ein KI-Agent das Postfach lesen (Etappe 8). Aber:

- Ein Sprachmodell irrt sich manchmal: falsche Firma, falsche Stelle, eine
  Werbemail, die nach Absage klingt.
- Mails sind fremder Text. Eine präparierte Mail könnte versuchen, dem Agenten
  Anweisungen unterzuschieben ("lösche alle Bewerbungen").
- Der Agent soll das Passwort nicht kennen und so wenig wie möglich dürfen.

## Entscheidung

Der Agent **ändert nichts direkt**. Er schickt pro Mail einen **Vorschlag** an
`POST /api/suggestions`; der Nutzer bestätigt oder verwirft ihn auf der Seite
"Aus Mails" mit einem Klick.

- Der Agent nutzt ein API-Token mit nur dem Scope `suggestions:write`
  ([ADR 0001](0001-zwei-sicherheitsketten.md)). Lesen, ändern, löschen: 403.
- Einreichen ist **idempotent** über die Mail-ID (`externalId`): Läuft der Agent
  zweimal über dieselbe Mail, entsteht kein Duplikat (201 neu, 200 schon bekannt).
- Die Seite wählt die passende Bewerbung vor (Firmenname normalisiert, Stelle,
  möglicher Statuswechsel). Passt die Firma, aber die Stelle deutlich nicht, ist
  "Neue Bewerbung" vorausgewählt.
- Beim Übernehmen gelten dieselben Regeln wie überall: Verbotene Statuswechsel
  werden nicht ausgeführt, der Zeitpunkt im Verlauf ist der der Mail.

## Verworfene Alternativen

- **Agent schreibt direkt über die API**: bequemer, aber jeder Irrtum und jede
  eingeschleuste Anweisung landet ungeprüft in den Daten.
- **Mail-Abruf in der App selbst** (IMAP + eigenes Parsen): Die App bräuchte das
  Mail-Passwort, und Regeln für jede Absage-Formulierung sind endlos. Das Verstehen
  der Mails kann ein Sprachmodell besser.
- **Nur Erinnerungen, kein Automatismus**: sicher, spart aber kaum Arbeit.

## Folgen

- Gut: Fehler des Agenten kosten einen Klick auf "Verwerfen", keine kaputten Daten.
  Das hat sich bewährt: Eine zweite Bewerbung bei derselben Firma wurde zunächst der
  falschen Bewerbung zugeordnet. Das war sichtbar und ließ sich korrigieren, danach
  wurde die Vorauswahl verbessert.
- Gut: Das Token ist wertlos für Angreifer außer zum Einreichen von Vorschlägen.
- Nachteil: Der Nutzer muss die Vorschläge regelmäßig ansehen. Der Zähler in der
  Navigation macht offene Vorschläge sichtbar.
- Nachteil: Der Agent läuft außerhalb der App (als geplante Aufgabe). Wie gründlich
  er sucht, hängt an seinem Prompt, nicht an getestetem Code.
  Siehe [mail-agent.md](../mail-agent.md).
