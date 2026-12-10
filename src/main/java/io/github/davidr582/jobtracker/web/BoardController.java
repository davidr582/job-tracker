package io.github.davidr582.jobtracker.web;

import static io.github.davidr582.jobtracker.application.ApplicationStatus.APPLIED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.INTERVIEW;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.OFFER;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.SCREENING;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WISHLIST;

import io.github.davidr582.jobtracker.application.ApplicationFilter;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.security.AppUser;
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
 */
@Controller
@RequestMapping("/board")
public class BoardController {

    /** Statuswerte mit eigener Spalte. Die Endzustände teilen sich die Spalte "Abgeschlossen". */
    static final List<ApplicationStatus> ACTIVE = List.of(WISHLIST, APPLIED, SCREENING, INTERVIEW, OFFER);

    /** Eine Spalte. {@code status == null} bedeutet "Abgeschlossen". */
    public record Column(ApplicationStatus status, List<ApplicationResponse> cards) {
    }

    private final JobApplicationService applications;

    public BoardController(JobApplicationService applications) {
        this.applications = applications;
    }

    @GetMapping
    String board(@AuthenticationPrincipal AppUser user, Model model) {
        model.addAttribute("columns", columns(user.id()));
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
        String error = null;
        try {
            applications.changeStatus(user.id(), id, status, version);
        } catch (ConflictException e) {
            // Verbotener Übergang oder veraltete Version: kein Absturz, sondern ein Hinweis
            error = e.getMessage();
        }
        if (htmxRequest != null) {
            model.addAttribute("columns", columns(user.id()));
            model.addAttribute("error", error);
            return "board :: board";   // nur das Fragment th:fragment="board"
        }
        if (error != null) {
            // "Flash"-Attribute überleben genau eine Weiterleitung
            redirect.addFlashAttribute("error", error);
        }
        return "redirect:/board";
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
