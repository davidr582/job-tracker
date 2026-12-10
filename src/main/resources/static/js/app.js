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

// "Kopieren"-Knopf: <button data-copy="#element-id"> kopiert den Text des Elements
// in die Zwischenablage und bestätigt das kurz auf dem Knopf.
document.addEventListener("click", async (event) => {
    const button = event.target.closest("[data-copy]");
    const source = button && document.querySelector(button.dataset.copy);
    if (!source) {
        return;
    }
    try {
        await navigator.clipboard.writeText(source.textContent.trim());
        button.textContent = "Kopiert ✓";
    } catch {
        // Ohne Zugriff auf die Zwischenablage (z. B. ohne HTTPS): Text markieren zum Selbstkopieren
        window.getSelection().selectAllChildren(source);
        button.textContent = "Markiert – Strg+C";
    }
});

// Seite "Aus Mails": Das Feld "Position" braucht man nur für eine neue Bewerbung.
// Ändert sich die Auswahl, wird es passend ein- oder ausgeblendet.
document.addEventListener("change", (event) => {
    const select = event.target.closest("[data-target-select]");
    const field = select?.form.querySelector("[data-new-only]");
    if (field) {
        field.hidden = select.value !== "new";
    }
});
