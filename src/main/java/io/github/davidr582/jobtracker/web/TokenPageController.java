package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.token.ApiTokenScope;
import io.github.davidr582.jobtracker.token.ApiTokenService;
import io.github.davidr582.jobtracker.token.ApiTokenService.CreatedToken;
import java.util.EnumSet;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Seite "API-Tokens": anlegen, ansehen, widerrufen.
 *
 * <p>Bewusst NUR in der Weboberfläche und nicht in der API: Wer ein API-Token
 * erbeutet, soll sich damit kein weiteres, mächtigeres Token ausstellen können.
 *
 * <p><b>Post/Redirect/Get und das neue Token:</b> Nach dem Anlegen leiten wir auf die
 * Liste um, damit ein Neuladen der Seite nicht ein zweites Token anlegt. Den Klartext
 * reichen wir als "Flash-Attribut" weiter: Spring legt ihn kurz in die Session und
 * löscht ihn nach der nächsten Anfrage wieder. Danach gibt es ihn nirgends mehr.
 */
@Controller
@RequestMapping("/settings/tokens")
public class TokenPageController {

    private final ApiTokenService tokens;
    private final boolean demoEnabled;
    private final String demoEmail;

    public TokenPageController(ApiTokenService tokens,
                               @Value("${jobtracker.demo.enabled}") boolean demoEnabled,
                               @Value("${jobtracker.demo.email}") String demoEmail) {
        this.tokens = tokens;
        this.demoEnabled = demoEnabled;
        this.demoEmail = demoEmail;
    }

    @GetMapping
    String list(@AuthenticationPrincipal AppUser user, Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new TokenForm());
        }
        model.addAttribute("tokens", tokens.findAll(user.id()));
        model.addAttribute("allScopes", EnumSet.allOf(ApiTokenScope.class));
        model.addAttribute("validityDays", ApiTokenService.VALIDITY_DAYS);
        model.addAttribute("demo", isDemo(user));
        return "settings/tokens";
    }

    @PostMapping
    String create(@AuthenticationPrincipal AppUser user, @ModelAttribute("form") TokenForm form,
                  RedirectAttributes redirect) {
        // Das Demo-Konto teilen sich alle Besucher. Ein Token dort wäre ein dauerhafter
        // Zugang, den sich jeder anlegen könnte.
        if (isDemo(user)) {
            redirect.addFlashAttribute("error", "Im Demo-Konto kann man keine Tokens anlegen.");
            return "redirect:/settings/tokens";
        }
        try {
            CreatedToken created = tokens.create(user.id(), form.getName(), form.getScopes(), form.getValidDays());
            redirect.addFlashAttribute("newToken", created.plainText());
            redirect.addFlashAttribute("newTokenName", created.token().name());
        } catch (BadRequestException | ConflictException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            redirect.addFlashAttribute("form", form);   // Eingaben nicht verlieren
        }
        return "redirect:/settings/tokens";
    }

    @PostMapping("/{id}/revoke")
    String revoke(@AuthenticationPrincipal AppUser user, @PathVariable Long id, RedirectAttributes redirect) {
        tokens.revoke(user.id(), id);
        redirect.addFlashAttribute("success", "Token widerrufen. Es funktioniert ab sofort nicht mehr.");
        return "redirect:/settings/tokens";
    }

    private boolean isDemo(AppUser user) {
        return demoEnabled && demoEmail.equalsIgnoreCase(user.email());
    }
}
