// Eigenes JavaScript der Weboberfläche.
//
// Bewusst eine eigene Datei statt <script>...</script> im HTML: Die
// Content-Security-Policy (SecurityConfig) erlaubt nur Skripte von unserem Server.

// htmx schickt Anfragen per JavaScript. Damit Spring Security sie annimmt, muss
// jede Anfrage das CSRF-Token im Header tragen. Das Token steht in einem <meta>-Tag
// im Kopf jeder Seite (fragments/layout.html).
document.addEventListener("htmx:configRequest", (event) => {
    const header = document.querySelector('meta[name="csrf-header"]');
    const token = document.querySelector('meta[name="csrf-token"]');
    if (header && token) {
        event.detail.headers[header.content] = token.content;
    }
});
