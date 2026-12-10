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

// Sicherheitsabfrage vor dem Absenden, z. B. beim Löschen:
//   <form data-confirm="Wirklich löschen?"> ... </form>
// Für normale Formulare (ohne htmx) über das "submit"-Ereignis ...
document.addEventListener("submit", (event) => {
    const message = event.target.dataset?.confirm;
    if (message && !event.target.hasAttribute("hx-post") && !window.confirm(message)) {
        event.preventDefault();
    }
});
// ... und für htmx-Formulare über htmx' eigenes Ereignis vor jeder Anfrage.
document.addEventListener("htmx:confirm", (event) => {
    const message = event.detail.elt.dataset?.confirm;
    if (message) {
        event.preventDefault();
        if (window.confirm(message)) {
            event.detail.issueRequest(true);
        }
    }
});
