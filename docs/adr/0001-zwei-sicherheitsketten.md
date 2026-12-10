# ADR 0001: Zwei Sicherheitsketten: Session für die Weboberfläche, Tokens für die API

- Status: akzeptiert
- Datum: 2026-12-10

## Kontext

Die App hat zwei Arten von Nutzern:

- **Menschen im Browser** (Weboberfläche ab Etappe 7). Sie erwarten Login per
  Formular, "eingeloggt bleiben" über ein Cookie und Schutz vor Angriffen wie CSRF.
- **Programme** (Swagger UI, `curl`, der Mail-Agent aus Etappe 8). Sie schicken bei
  jeder Anfrage einen Ausweis im Header mit und haben keinen Browser.

Die REST-API mit JWT gab es schon (Etappe 4). Ein Agent soll außerdem nur das dürfen,
was er braucht, und nie das Passwort kennen.

## Entscheidung

Zwei getrennte `SecurityFilterChain`s in
[`SecurityConfig`](../../src/main/java/io/github/davidr582/jobtracker/security/SecurityConfig.java):

1. **API-Kette** (`@Order(1)`, gilt nur für `/api/**`): zustandslos, kein CSRF, ein
   Bearer-Token pro Anfrage. Zwei Arten von Token, unterschieden am Präfix:
   - **JWT** aus `/api/auth/login`: selbst signiert (HS256), gilt eine Stunde, trägt
     die Rolle (`ROLE_USER`/`ROLE_ADMIN`) und darf alles, was der Nutzer darf.
   - **Persönliches API-Token** `jt_...`: in der Weboberfläche erzeugt, nur als
     SHA-256-Hash gespeichert, mit Ablaufdatum, widerrufbar und mit **Scopes**
     statt Rolle (z. B. nur `suggestions:write`).
2. **Web-Kette** (`@Order(2)`, alles andere): Formular-Login, Session-Cookie,
   CSRF-Schutz, strenge Content-Security-Policy.

Beide Ketten nutzen dieselben Services. "Nur eigene Daten" gilt also überall gleich.

## Verworfene Alternativen

- **JWT auch im Browser** (im `localStorage` oder einem Cookie): Ein Token im
  `localStorage` kann jedes eingeschleuste Skript stehlen; ein JWT-Cookie braucht
  wieder CSRF-Schutz und lässt sich vor Ablauf nicht widerrufen. Die Session bringt
  das alles von Haus aus mit.
- **Sessions auch für die API**: Programme müssten Cookies verwalten, und jeder
  Client bräuchte ein CSRF-Token. Für Maschinen unpraktisch.
- **Externer Identity-Provider** (Keycloak, Auth0): sauber, aber für ein Ein-Personen-
  Projekt auf einem 1-GB-Server zu schwer bzw. kostenpflichtig ab einer gewissen Größe.
- **Agent bekommt ein normales JWT**: Er könnte dann alles löschen, und das JWT läuft
  nach einer Stunde ab. Darum die API-Tokens mit Scopes.

## Folgen

- Gut: Jede Seite bekommt das passende Verfahren, ohne Kompromisse. Ein gestohlenes
  API-Token kann nur Vorschläge einreichen, und man widerruft es mit einem Klick.
- Gut: Die Regeln stehen an einer Stelle und sind durch Tests abgesichert
  (401/403 je Token-Art, CSRF, CSP).
- Nachteil: Zwei Ketten sind schwerer zu verstehen als eine. Die Reihenfolge
  (`@Order`) ist wichtig, und ein Fehler kann eine Kette aushebeln. Beispiel aus der
  Praxis: Ein als Bean registrierter `AuthenticationProvider` hätte den Formular-Login
  stillschweigend ersetzt. Deshalb wird er in der `SecurityConfig` von Hand gebaut.
- Nachteil: Ein JWT lässt sich vor Ablauf nicht widerrufen. Bei einer Stunde
  Gültigkeit vertretbar.
