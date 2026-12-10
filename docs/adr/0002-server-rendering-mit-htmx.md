# ADR 0002: Weboberfläche serverseitig mit Thymeleaf und htmx statt Single-Page-App

- Status: akzeptiert
- Datum: 2026-12-10

## Kontext

Etappe 7 braucht eine Weboberfläche: Board, Formulare, Statistik mit Diagrammen.
Die REST-API existiert schon. Rahmenbedingungen:

- Ein Entwickler, Schwerpunkt Java-Backend.
- Der Server hat 1 GB RAM; ein zusätzlicher Node-Dienst wäre teuer.
- Sicherheit soll vorzeigbar sein (CSRF, Content-Security-Policy ohne Inline-Skripte).

## Entscheidung

Die Seiten rendert der Server mit **Thymeleaf**. **htmx** tauscht an wenigen Stellen
nur einen Ausschnitt der Seite aus (Status auf dem Board ändern, Interviews), ohne
selbst geschriebenes Frontend-Framework. Styling mit **Pico CSS**, Diagramme mit
**Chart.js**. Alle Bibliotheken kommen als WebJars vom eigenen Server.

Die Controller der Weboberfläche rufen dieselben Services wie die API auf, nicht die
API per HTTP.

## Verworfene Alternativen

- **React/Angular/Vue als Single-Page-App**: zweite Sprache, zweites Build-System,
  zweite Testlandschaft, ein JWT im Browser (siehe [ADR 0001](0001-zwei-sicherheitsketten.md)).
  Für ein Backend-Portfolio viel Aufwand an der falschen Stelle.
- **Reines HTML ohne htmx**: funktioniert (und bleibt der Rückfall ohne JavaScript),
  aber jede kleine Änderung lädt die ganze Seite neu.
- **Bibliotheken per CDN einbinden**: weniger Aufwand, aber die CSP müsste fremde
  Domains erlauben, und die Seite hinge von einem Dritten ab.

## Folgen

- Gut: Ein Build (`mvnw verify`), eine Sprache, ein Deployment. Die Web-Seiten werden
  mit denselben Werkzeugen getestet wie die API (`MockMvcTester`).
- Gut: Alles funktioniert auch ohne JavaScript; htmx verbessert nur.
- Gut: Strikte CSP möglich: keine Inline-Skripte, Diagrammdaten kommen über
  `data-*`-Attribute.
- Nachteil: Sehr interaktive Funktionen (z. B. Drag & Drop auf dem Board) sind
  mühsamer als mit einem Frontend-Framework. Das Board nutzt deshalb eine Auswahlliste.
- Nachteil: Die Weboberfläche ist nicht von der API entkoppelt. Ein zweiter Client
  (z. B. eine App) müsste die API nutzen, die zum Glück schon existiert.
