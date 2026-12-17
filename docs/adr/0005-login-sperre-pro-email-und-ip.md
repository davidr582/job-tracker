# 0005: Login-Sperre pro E-Mail und IP, im Arbeitsspeicher

- **Status:** akzeptiert
- **Datum:** 2026-12-17

## Kontext

Die App ist öffentlich erreichbar. Ohne Bremse kann ein Programm beliebig viele
Passwörter pro Sekunde ausprobieren, über das Login-Formular wie über
`POST /api/auth/login`. Jeder Versuch kostet außerdem eine BCrypt-Rechnung (~100 ms CPU),
auf einer VM mit 1 GB RAM und wenig CPU ist das auch ein Weg, den Server auszulasten.

## Entscheidung

- Nach **5 Fehlversuchen für dieselbe E-Mail von derselben IP** innerhalb von 15 Minuten
  ist der Login für diese Kombination **15 Minuten gesperrt**.
- Zusätzlich sperren **20 Fehlversuche einer IP**, egal für welche Konten (gegen
  "Password Spraying": ein häufiges Passwort bei vielen Konten).
- Geprüft wird **vor** der Passwortprüfung; während der Sperre hilft auch das richtige
  Passwort nicht. API: `429 Too Many Requests` mit `Retry-After`. Formular: Hinweis auf
  der Login-Seite.
- Ein erfolgreicher Login setzt nur den Zähler für E-Mail + IP zurück, nicht den der IP.
- Die Zähler liegen im **Arbeitsspeicher** (Caffeine-Cache mit Obergrenze), Werte
  einstellbar unter `jobtracker.login.*`.

## Verworfene Alternativen

- **Sperre nur pro Konto:** Dann könnte jeder ein fremdes Konto aussperren, indem er
  absichtlich falsche Passwörter schickt.
- **Sperre nur pro IP:** Hinter einem gemeinsamen Anschluss (Firma, Uni) träfe ein
  Tippfehler-Marathon alle; und ein Angreifer mit vielen IPs bliebe unbemerkt pro Konto.
- **Zähler in der Datenbank:** übersteht Neustarts und mehrere Instanzen, kostet aber
  Schreibzugriffe bei jedem Fehlversuch und eine Tabelle, die man aufräumen muss. Es
  gibt genau eine Instanz; ein Neustart, der Zähler leert, ist hinnehmbar.
- **Captcha:** braucht meist einen fremden Dienst (Datenschutz, Abhängigkeit, Kosten).
- **Fail2ban auf dem Server:** sähe nur die Logs von Caddy, nicht ob ein Login
  fehlschlug, und wäre außerhalb der App nicht testbar.

## Folgen

- Gut: kein neuer Dienst, keine Kosten, vollständig mit Unit-, Integrations- und
  Browser-Tests abgedeckt.
- Gut: Die Sperre verrät nicht, ob es eine E-Mail gibt (unbekannte zählen genauso).
- Nachteil: Ein Angreifer mit vielen IP-Adressen (Botnetz) wird nur gebremst, nicht
  gestoppt. Dagegen helfen nur starke Passwörter oder ein zweiter Faktor.
- Nachteil: Nach einem Neustart sind die Zähler leer.
- Voraussetzung: Die App muss die echte Besucher-IP sehen. Hinter Caddy sorgt
  `server.forward-headers-strategy=native` dafür; Caddy überschreibt `X-Forwarded-For`
  aus der Anfrage, ein Angreifer kann seine IP also nicht vortäuschen.
