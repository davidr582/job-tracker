package io.github.davidr582.jobtracker.web;

import static io.github.davidr582.jobtracker.application.ApplicationStatus.ACCEPTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.APPLIED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.INTERVIEW;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.OFFER;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.REJECTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.SCREENING;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WISHLIST;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WITHDRAWN;

import io.github.davidr582.jobtracker.application.ApplicationFilter;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.FollowUpService;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.security.AppUser;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Das Kanban-Board: eine Spalte pro Status, darin die Bewerbungen als Karten.
 *
 * <p><b>htmx:</b> Ändert man auf einer Karte den Status, schickt htmx das Formular im
 * Hintergrund ab und ersetzt nur das Board durch die Antwort (ein HTML-Schnipsel),
 * statt die ganze Seite neu zu laden. Erkennbar ist eine htmx-Anfrage am Header
 * {@code HX-Request}. Ohne JavaScript funktioniert dasselbe Formular ganz normal:
 * Dann antworten wir mit einer Weiterleitung auf die komplette Seite.
 *
 * <p><b>Drag &amp; Drop</b> (app.js) schickt beim Loslassen einer Karte dieselbe Anfrage
 * wie die Auswahlliste. Der Server prüft die Regeln, das JavaScript zeigt nur vorab,
 * welche Spalten erlaubt sind.
 *
 * <p><b>Rückgängig:</b> Nach jedem Verschieben zeigt das Board einen Hinweis mit
 * "Rückgängig"-Knopf. Der nimmt den letzten Statuswechsel zurück.
 */
@Controller
@RequestMapping("/board")
public class BoardController {

    /** Statuswerte mit eigener Spalte. Die Endzustände teilen sich die Spalte "Abgeschlossen". */
    static final List<ApplicationStatus> ACTIVE = List.of(WISHLIST, APPLIED, SCREENING, INTERVIEW, OFFER);

    /** Die Endzustände, auf die man in der Spalte "Abgeschlossen" eine Karte fallen lassen kann. */
    static final List<ApplicationStatus> FINAL = List.of(ACCEPTED, REJECTED, WITHDRAWN);

    /** Eine Spalte. {@code status == null} bedeutet "Abgeschlossen". */
    public record Column(ApplicationStatus status, List<ApplicationResponse> cards) {

        /** Wohin eine hier abgelegte Karte wechselt: der Spaltenstatus oder einer der Endzustände. */
        public List<ApplicationStatus> dropTargets() {
            return status == null ? FINAL : List.of(status);
        }
    }

    /**
     * Hinweis über dem Board nach einem Wechsel: "„Java Dev“ → Interview [Rückgängig]".
     *
     * <p>Serializable, weil er ohne JavaScript als Flash-Attribut in der Session
     * eine Weiterleitung überdauern muss.
     *
     * @param undone true, wenn gerade ein Wechsel zurückgenommen wurde (dann ohne Knopf)
     */
    public record Moved(Long id, String position, ApplicationStatus status, Long version, boolean undone)
            implements Serializable {

        static Moved of(ApplicationResponse app, boolean undone) {
            return new Moved(app.id(), app.position(), app.status(), app.version(), undone);
        }
    }

    private final JobApplicationService applications;
    private final FollowUpService followUps;

    public BoardController(JobApplicationService applications, FollowUpService followUps) {
        this.applications = applications;
        this.followUps = followUps;
    }

    @GetMapping
    String board(@AuthenticationPrincipal AppUser user, Model model) {
        addBoard(user, model);
        return "board";
    }

    @PostMapping("/applications/{id}/status")
    String changeStatus(@AuthenticationPrincipal AppUser user,
                        @PathVariable Long id,
                        @RequestParam ApplicationStatus status,
                        @RequestParam(required = false) Long version,
                        @RequestHeader(value = "HX-Request", required = false) String htmxRequest,
                        Model model,
                        RedirectAttributes redirect) {
        Moved moved = null;
        String error = null;
        try {
            ApplicationStatus before = applications.findById(user.id(), id).status();
            ApplicationResponse after = applications.changeStatus(user.id(), id, status, version);
            // Nur bei einem echten Wechsel gibt es etwas rückgängig zu machen
            if (after.status() != before) {
                moved = Moved.of(after, false);
            }
        } catch (ConflictException e) {
            // Verbotener Übergang oder veraltete Version: kein Absturz, sondern ein Hinweis
            error = e.getMessage();
        }
        return respond(user, htmxRequest, moved, error, model, redirect);
    }

    @PostMapping("/applications/{id}/status/undo")
    String undoStatus(@AuthenticationPrincipal AppUser user,
                      @PathVariable Long id,
                      @RequestParam(required = false) Long version,
                      @RequestHeader(value = "HX-Request", required = false) String htmxRequest,
                      Model model,
                      RedirectAttributes redirect) {
        Moved moved = null;
        String error = null;
        try {
            moved = Moved.of(applications.undoLastStatusChange(user.id(), id, version), true);
        } catch (ConflictException e) {
            error = e.getMessage();
        }
        return respond(user, htmxRequest, moved, error, model, redirect);
    }

    /** htmx bekommt nur das Board-Fragment, ein normales Formular eine Weiterleitung. */
    private String respond(AppUser user, String htmxRequest, Moved moved, String error,
                           Model model, RedirectAttributes redirect) {
        if (htmxRequest != null) {
            addBoard(user, model);
            model.addAttribute("moved", moved);
            model.addAttribute("error", error);
            return "board :: board";   // nur das Fragment th:fragment="board"
        }
        // "Flash"-Attribute überleben genau eine Weiterleitung
        if (moved != null) {
            redirect.addFlashAttribute("moved", moved);
        }
        if (error != null) {
            redirect.addFlashAttribute("error", error);
        }
        return "redirect:/board";
    }

    /** Spalten und die überfälligen Karten (ID → Tage ohne Aktivität) für "Nachfassen?". */
    private void addBoard(AppUser user, Model model) {
        model.addAttribute("columns", columns(user.id()));
        model.addAttribute("overdue", followUps.overdue(user.id()));
    }

    private List<Column> columns(Long ownerId) {
        List<ApplicationResponse> all = applications.findAll(ownerId,
                new ApplicationFilter(null, null, null, null),
                Pageable.unpaged(Sort.by(Sort.Direction.DESC, "updatedAt"))).getContent();

        List<Column> columns = new ArrayList<>();
        for (ApplicationStatus status : ACTIVE) {
            columns.add(new Column(status, all.stream().filter(a -> a.status() == status).toList()));
        }
        columns.add(new Column(null, all.stream().filter(a -> a.status().isFinal()).toList()));
        return columns;
    }
}
