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

// ---------------------------------------------------------------- Board: Drag & Drop
//
// Karten tragen data-move-url, data-version und data-allowed (erlaubte nächste
// Status). Ablageziele tragen data-drop-status. Beim Loslassen schicken wir per
// htmx dieselbe Anfrage wie die Auswahlliste "Verschieben …" und ersetzen das Board.
// Die Regeln prüft der Server; hier wird nur vorab hervorgehoben, was erlaubt ist.
//
// Die Auswahlliste bleibt: für Tastatur, Screenreader und Handys (HTML-Drag-&-Drop
// funktioniert mit Touch nicht überall).
let draggedCard = null;

// Ereignisse können auch an Textknoten hängen; wir brauchen immer ein Element.
const elementOf = (event) => (event.target instanceof Element ? event.target : event.target.parentElement);

function endDrag() {
    document.querySelectorAll(".dragging, .drop-ok, .drop-hover, .is-dragged").forEach((el) =>
        el.classList.remove("dragging", "drop-ok", "drop-hover", "is-dragged"));
    draggedCard = null;
}

document.addEventListener("dragstart", (event) => {
    const card = elementOf(event)?.closest(".card[data-move-url]");
    if (!card) {
        return;
    }
    draggedCard = card;
    event.dataTransfer.effectAllowed = "move";
    event.dataTransfer.setData("text/plain", card.id); // Firefox startet ohne Daten kein Ziehen
    const allowed = card.dataset.allowed.split(" ");
    const board = card.closest("#board");
    board.classList.add("dragging");
    card.classList.add("is-dragged");
    board.querySelectorAll("[data-drop-status]").forEach((target) =>
        target.classList.toggle("drop-ok", allowed.includes(target.dataset.dropStatus)));
});

document.addEventListener("dragover", (event) => {
    // Innerstes Ziel zuerst: In "Abgeschlossen" gewinnt das Feld, nicht die Spalte
    const target = draggedCard && elementOf(event)?.closest("[data-drop-status]");
    document.querySelectorAll(".drop-hover").forEach((el) => el !== target && el.classList.remove("drop-hover"));
    if (target?.classList.contains("drop-ok")) {
        event.preventDefault(); // erst das erlaubt das Ablegen hier
        event.dataTransfer.dropEffect = "move";
        target.classList.add("drop-hover");
    }
});

document.addEventListener("drop", (event) => {
    const target = draggedCard && elementOf(event)?.closest("[data-drop-status].drop-ok");
    if (!target) {
        return;
    }
    event.preventDefault();
    const card = draggedCard;
    endDrag();
    htmx.ajax("POST", card.dataset.moveUrl, {
        target: "#board",
        swap: "outerHTML",
        values: { status: target.dataset.dropStatus, version: card.dataset.version },
    });
});

document.addEventListener("dragend", endDrag);
