package io.github.davidr582.jobtracker.browser;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Tracing;
import com.microsoft.playwright.options.AriaRole;
import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Browser-Tests: Ein echter Chromium klickt sich durch die Weboberfläche.
 *
 * <p><b>Warum zusätzlich zu den MockMvc-Tests?</b> MockMvc prüft nur, welches HTML der
 * Server schickt. Ob htmx die Antwort richtig einsetzt, ob Drag &amp; Drop in app.js
 * funktioniert und ob die Content-Security-Policy ein Skript blockiert, sieht man
 * nur in einem Browser, der JavaScript wirklich ausführt.
 *
 * <p><b>Aufbau:</b>
 * <ul>
 *   <li>{@code RANDOM_PORT}: Spring startet die App auf einem freien Port, wie im Betrieb.</li>
 *   <li>Testcontainers liefert wie bei den anderen Integrationstests ein echtes PostgreSQL.</li>
 *   <li>Playwright startet den Browser einmal pro Klasse ({@code @BeforeAll}), aber jeder
 *       Test bekommt einen frischen "Context" mit eigenen Cookies, also ohne Login.</li>
 *   <li>Testdaten legen wir direkt über die Services an. Durch die Oberfläche klicken wir
 *       nur das, was wir prüfen wollen. Das macht die Tests schneller und stabiler.</li>
 * </ul>
 *
 * <p>Nach jedem Test muss die Browser-Konsole fehlerfrei sein. So fällt z. B. auf, wenn
 * die Content-Security-Policy ein Skript oder einen Style blockiert.
 *
 * <p><b>Fehlersuche:</b> Jeder Test wird als "Trace" aufgezeichnet (Screenshots, DOM,
 * Netzwerk) und unter {@code target/playwright-traces/} gespeichert. Ansehen mit
 * <a href="https://trace.playwright.dev">trace.playwright.dev</a> (Datei hineinziehen,
 * alles bleibt im eigenen Browser). Die CI hängt die Traces an, wenn ein Test fehlschlägt.
 *
 * <p>Ohne Browser-Tests bauen: {@code ./mvnw verify -DexcludedGroups=browser}
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@Tag("browser")
class BoardBrowserTest {

    private static final String PASSWORD = "geheim123";

    private static Playwright playwright;
    private static Browser browser;

    @LocalServerPort
    int port;
    @Autowired
    UserAccountRepository users;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    CompanyService companies;
    @Autowired
    JobApplicationService applications;

    private BrowserContext context;
    private Page page;
    private final List<String> consoleErrors = new ArrayList<>();
    private Long userId;
    private String email;

    @BeforeAll
    static void launchBrowser() {
        playwright = Playwright.create();
        browser = playwright.chromium().launch();   // ohne Fenster ("headless")
    }

    @AfterAll
    static void closeBrowser() {
        playwright.close();   // schließt auch den Browser
    }

    @BeforeEach
    void openPage() {
        email = "browser-" + UUID.randomUUID() + "@example.com";
        UserAccount account = users.save(new UserAccount(email, passwordEncoder.encode(PASSWORD), Role.USER));
        userId = account.getId();

        // baseURL: page.navigate("/board") geht dann an http://localhost:<port>/board
        context = browser.newContext(new Browser.NewContextOptions().setBaseURL("http://localhost:" + port));
        context.tracing().start(new Tracing.StartOptions().setScreenshots(true).setSnapshots(true));
        page = context.newPage();
        page.onConsoleMessage(message -> {
            if ("error".equals(message.type())) {
                consoleErrors.add(message.text());
            }
        });
        page.onPageError(consoleErrors::add);
    }

    @AfterEach
    void closePage(TestInfo test) {
        context.tracing().stop(new Tracing.StopOptions()
                .setPath(Path.of("target", "playwright-traces", test.getTestMethod().orElseThrow().getName() + ".zip")));
        context.close();
        Assertions.assertThat(consoleErrors).as("Fehler in der Browser-Konsole").isEmpty();
    }

    // ------------------------------------------------------------------ Tests

    @Test
    void login_createApplication_andFindItOnTheBoard() {
        login();

        page.navigate("/applications/new");
        page.getByLabel("Position *").fill("Java-Entwickler");
        page.getByLabel("… oder neue Firma").fill("Browser GmbH");
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Anlegen")).click();

        assertThat(page.locator("h1")).hasText("Java-Entwickler");
        page.navigate("/board");
        assertThat(column(ApplicationStatus.WISHLIST).locator(".card")).containsText("Java-Entwickler");
    }

    @Test
    void dragAndDrop_movesTheCard_andUndoPutsItBack() {
        ApplicationResponse app = createApplication("Backend Developer", ApplicationStatus.APPLIED);
        login();

        drag(card(app), column(ApplicationStatus.INTERVIEW));

        assertThat(column(ApplicationStatus.INTERVIEW).locator("#card-" + app.id())).isVisible();
        assertThat(page.locator(".notice.moved")).containsText("Interview");
        Assertions.assertThat(statusOf(app)).isEqualTo(ApplicationStatus.INTERVIEW);

        page.locator(".notice.moved").getByText("Rückgängig").click();

        assertThat(column(ApplicationStatus.APPLIED).locator("#card-" + app.id())).isVisible();
        assertThat(page.locator(".notice.moved")).containsText("Zurückgenommen");
        Assertions.assertThat(statusOf(app)).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void dragOntoAForbiddenColumn_changesNothing() {
        ApplicationResponse app = createApplication("Frontend Developer", ApplicationStatus.APPLIED);
        login();

        drag(card(app), column(ApplicationStatus.WISHLIST));   // zurück auf die Merkliste ist verboten

        assertThat(column(ApplicationStatus.APPLIED).locator("#card-" + app.id())).isVisible();
        assertThat(page.locator(".notice")).hasCount(0);
        assertThat(page.locator(".dragging, .drop-ok, .drop-hover")).hasCount(0);   // Hervorhebung aufgeräumt
        Assertions.assertThat(statusOf(app)).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void dragIntoTheClosedColumn_usesTheDropFields() {
        ApplicationResponse app = createApplication("Fullstack Developer", ApplicationStatus.INTERVIEW);
        login();

        // Die Felder "Angenommen / Absage / Zurückgezogen" erscheinen erst beim Ziehen
        Locator rejected = page.locator(".dropzone[data-drop-status=REJECTED]");
        assertThat(rejected).isHidden();
        drag(card(app), rejected);

        Locator closed = page.locator("section.column:has(.dropzones)");
        assertThat(closed.locator("#card-" + app.id() + " mark")).hasText("Absage");
        Assertions.assertThat(statusOf(app)).isEqualTo(ApplicationStatus.REJECTED);
    }

    @Test
    void selectList_stillMovesCardsWithoutDragging() {
        ApplicationResponse app = createApplication("Spring Developer", ApplicationStatus.WISHLIST);
        login();

        card(app).locator("select").selectOption("APPLIED");

        assertThat(column(ApplicationStatus.APPLIED).locator("#card-" + app.id())).isVisible();
        Assertions.assertThat(statusOf(app)).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void detailPage_undoAsksFirst_andOnlyActsAfterConfirming() {
        ApplicationResponse app = createApplication("Platform Engineer", ApplicationStatus.APPLIED);
        applications.changeStatus(userId, app.id(), ApplicationStatus.OFFER, null);
        login();
        page.navigate("/applications/" + app.id());
        Locator undo = page.getByText("Letzten Wechsel rückgängig");

        // "Abbrechen" in der Sicherheitsabfrage: nichts passiert
        page.onceDialog(dialog -> dialog.dismiss());
        undo.click();
        Assertions.assertThat(statusOf(app)).isEqualTo(ApplicationStatus.OFFER);

        // "OK": der Wechsel wird zurückgenommen
        page.onceDialog(dialog -> {
            Assertions.assertThat(dialog.message()).contains("Beworben");
            dialog.accept();
        });
        undo.click();
        assertThat(page.locator("dd mark")).hasText("Beworben");
        Assertions.assertThat(statusOf(app)).isEqualTo(ApplicationStatus.APPLIED);
    }

    @Test
    void detailPage_activity_removesTheFollowUpHintWithoutReload() {
        ApplicationResponse app = createApplication("Data Engineer", ApplicationStatus.APPLIED,
                LocalDate.now().minusDays(40));
        login();
        page.navigate("/applications/" + app.id());
        assertThat(page.locator("#follow-up")).containsText("Nachfassen?");

        Locator section = page.locator("#activities");
        section.getByText("Aktivität eintragen").click();
        section.getByLabel("Art *").selectOption("FOLLOW_UP");
        section.getByLabel("Was ist passiert? *").fill("Per Mail nach dem Stand gefragt");
        section.getByRole(AriaRole.BUTTON, new Locator.GetByRoleOptions().setName("Eintragen").setExact(true)).click();

        assertThat(page.locator(".activities li")).containsText("Per Mail nach dem Stand gefragt");
        assertThat(page.locator("#follow-up")).not().containsText("Nachfassen?");   // htmx "out of band"
        assertThat(page.locator("#follow-up")).hasCount(1);                         // ersetzt, nicht verdoppelt
    }

    @Test
    void login_isLockedAfterFiveWrongPasswords_evenForTheRightOne() {
        for (int i = 0; i < 5; i++) {
            submitLogin("falsch123");
        }
        assertThat(page.locator(".notice.error")).containsText("für 15 Minuten gesperrt");

        submitLogin(PASSWORD);   // richtig, aber zu spät

        assertThat(page).hasURL(Pattern.compile(".*/login\\?locked=15$"));
        assertThat(page.locator(".notice.error")).containsText("Zu viele Fehlversuche");
    }

    // ------------------------------------------------------------------ Hilfsmethoden

    private void submitLogin(String password) {
        page.navigate("/login");
        page.locator("input[name=email]").fill(email);
        page.locator("input[name=password]").fill(password);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Anmelden").setExact(true)).click();
        page.waitForURL("**/login?*");
    }

    private void login() {
        page.navigate("/login");
        page.locator("input[name=email]").fill(email);
        page.locator("input[name=password]").fill(PASSWORD);
        page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Anmelden").setExact(true)).click();
        page.waitForURL("**/board");
    }

    /**
     * Zieht eine Karte mit der Maus auf ein Ziel, Schritt für Schritt wie ein Mensch.
     *
     * <p>Playwrights {@code dragTo()} würde vor dem Ziehen warten, bis das Ziel sichtbar
     * ist. Die Felder in "Abgeschlossen" erscheinen aber erst WÄHREND des Ziehens.
     * Darum: drücken, ein Stück bewegen (das löst "dragstart" aus), dann zum Ziel.
     */
    private void drag(Locator source, Locator target) {
        source.locator("strong").hover();
        page.mouse().down();
        var box = source.boundingBox();
        page.mouse().move(box.x + box.width / 2 + 10, box.y + box.height / 2 + 10,
                new Mouse.MoveOptions().setSteps(5));
        target.hover();
        page.mouse().up();
        page.waitForLoadState();
    }

    private Locator card(ApplicationResponse app) {
        return page.locator("#card-" + app.id());
    }

    /** Eine aktive Spalte, erkannt an ihrem Ablageziel (die Überschrift steht auch in Karten). */
    private Locator column(ApplicationStatus status) {
        return page.locator("section.column[data-drop-status=" + status + "]");
    }

    private ApplicationResponse createApplication(String position, ApplicationStatus status) {
        return createApplication(position, status, null);
    }

    private ApplicationResponse createApplication(String position, ApplicationStatus status, LocalDate appliedOn) {
        Long companyId = companies.create(userId,
                new CompanyRequest("Firma " + UUID.randomUUID(), null, null, null)).id();
        return applications.create(userId, new CreateApplicationRequest(
                position, companyId, status, null, null, appliedOn, null, Set.of()));
    }

    private ApplicationStatus statusOf(ApplicationResponse app) {
        return applications.findById(userId, app.id()).status();
    }
}
