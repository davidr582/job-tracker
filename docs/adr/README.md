# Architekturentscheidungen (ADRs)

Ein ADR (*Architecture Decision Record*) hält eine wichtige Entscheidung fest: das
Problem, die Wahl, die verworfenen Alternativen und die Folgen, auch die Nachteile.
Den Code sieht man, das *Warum* nicht. Dafür sind diese Seiten da.

Regeln: fortlaufend nummeriert, nachträglich nicht umgeschrieben. Ändert sich eine
Entscheidung, kommt ein neues ADR dazu und das alte bekommt den Status
"ersetzt durch ADR nnnn". Vorlage: [`0000-vorlage.md`](0000-vorlage.md).

| Nr. | Entscheidung | Status |
|---|---|---|
| [0001](0001-zwei-sicherheitsketten.md) | Zwei Sicherheitsketten: Session für die Weboberfläche, Tokens für die API | akzeptiert |
| [0002](0002-server-rendering-mit-htmx.md) | Weboberfläche serverseitig mit Thymeleaf und htmx statt Single-Page-App | akzeptiert |
| [0003](0003-agent-macht-nur-vorschlaege.md) | Der Mail-Agent macht nur Vorschläge, ein Mensch entscheidet | akzeptiert |
| [0004](0004-betrieb-auf-gratis-vm.md) | Betrieb auf einer kostenlosen VM mit Docker Compose und Caddy | akzeptiert |
| [0005](0005-login-sperre-pro-email-und-ip.md) | Login-Sperre pro E-Mail und IP, im Arbeitsspeicher | akzeptiert |
