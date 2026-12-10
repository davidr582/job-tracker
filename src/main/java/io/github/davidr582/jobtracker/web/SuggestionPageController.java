package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.suggestion.SuggestionService;
import io.github.davidr582.jobtracker.suggestion.SuggestionService.AcceptResult;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Seite "Aus Mails": Hier entscheidet der Mensch, was der Agent vorgeschlagen hat.
 *
 * <p>Pro Vorschlag ein Formular mit einer Auswahl "In welche Bewerbung?" (die passendste
 * ist vorausgewählt) und zwei Knöpfen: Übernehmen oder Verwerfen. Im Normalfall ist das
 * genau ein Klick.
 */
@Controller
@RequestMapping("/suggestions")
public class SuggestionPageController {

    /** Wert der Auswahl für "neue Bewerbung anlegen". */
    static final String NEW_APPLICATION = "new";

    private final SuggestionService suggestions;
    private final MessageSource messages;

    public SuggestionPageController(SuggestionService suggestions, MessageSource messages) {
        this.suggestions = suggestions;
        this.messages = messages;
    }

    @GetMapping
    String list(@AuthenticationPrincipal AppUser user, Model model) {
        model.addAttribute("pending", suggestions.pending(user.id()));
        model.addAttribute("handled", suggestions.recentlyHandled(user.id()));
        model.addAttribute("newApplication", NEW_APPLICATION);
        return "suggestions";
    }

    @PostMapping("/{id}/accept")
    String accept(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                  @RequestParam String target, @RequestParam(required = false) String position,
                  RedirectAttributes redirect) {
        try {
            AcceptResult result = suggestions.accept(user.id(), id, parseTarget(target), position);
            redirect.addFlashAttribute("success", describe(result));
            redirect.addFlashAttribute("successLink", "/applications/" + result.applicationId());
        } catch (BadRequestException | ConflictException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/suggestions";
    }

    @PostMapping("/{id}/dismiss")
    String dismiss(@AuthenticationPrincipal AppUser user, @PathVariable Long id, RedirectAttributes redirect) {
        try {
            suggestions.dismiss(user.id(), id);
            redirect.addFlashAttribute("success", "Vorschlag verworfen.");
        } catch (ConflictException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/suggestions";
    }

    private static Long parseTarget(String target) {
        if (NEW_APPLICATION.equals(target)) {
            return null;
        }
        try {
            return Long.valueOf(target);
        } catch (NumberFormatException e) {
            throw new BadRequestException("Ungültige Auswahl.");
        }
    }

    private String describe(AcceptResult result) {
        if (result.created()) {
            return "Übernommen: neue Bewerbung angelegt (Status „%s“).".formatted(label(result.suggested()));
        }
        if (result.skippedFrom() != null) {
            return "Verknüpft, aber Status nicht geändert: Von „%s“ nach „%s“ ist kein erlaubter Wechsel."
                    .formatted(label(result.skippedFrom()), label(result.suggested()));
        }
        return "Übernommen: Status ist jetzt „%s“.".formatted(label(result.suggested()));
    }

    /** Der deutsche Name aus messages.properties, z. B. REJECTED → "Absage". */
    private String label(ApplicationStatus status) {
        return messages.getMessage("status." + status.name(), null, status.name(), Locale.GERMAN);
    }
}
