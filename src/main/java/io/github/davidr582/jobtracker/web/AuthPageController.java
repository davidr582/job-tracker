package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.auth.AuthService;
import io.github.davidr582.jobtracker.auth.dto.RegisterRequest;
import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * Login- und Registrierungsseite.
 *
 * <p>Ein {@code @Controller} (ohne "Rest") liefert keine Daten, sondern den Namen einer
 * Vorlage, z. B. {@code "login"} → {@code templates/login.html}. Thymeleaf füllt sie mit
 * den Werten aus dem {@code Model} und schickt fertiges HTML an den Browser.
 *
 * <p>Den Login selbst ({@code POST /login}) erledigt Spring Security, siehe SecurityConfig.
 */
@Controller
public class AuthPageController {

    private final AuthService authService;

    public AuthPageController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping("/")
    String home() {
        return "redirect:/board";
    }

    /** Zeigt den Knopf "Demo ausprobieren", wenn das Demo-Konto eingeschaltet ist. */
    @GetMapping("/login")
    String login(@Value("${jobtracker.demo.enabled}") boolean demoEnabled, Model model) {
        model.addAttribute("demoEnabled", demoEnabled);
        return "login";
    }

    @GetMapping("/register")
    String registerForm(@ModelAttribute("form") RegisterForm form) {
        return "register";
    }

    /**
     * {@code @Valid} prüft die Regeln aus {@link RegisterForm}. Fehler landen im
     * {@link BindingResult} statt als Exception: Dann zeigen wir einfach das Formular
     * nochmal, mit Fehlermeldungen an den Feldern.
     *
     * <p>Nach Erfolg leiten wir weiter ("redirect"), statt direkt eine Seite zu zeigen.
     * Sonst würde ein Neuladen der Seite (F5) das Formular ein zweites Mal abschicken.
     * Das Muster heißt Post/Redirect/Get.
     */
    @PostMapping("/register")
    String register(@Valid @ModelAttribute("form") RegisterForm form, BindingResult result) {
        if (result.hasErrors()) {
            return "register";
        }
        try {
            authService.register(new RegisterRequest(form.getEmail(), form.getPassword()));
        } catch (ConflictException e) {
            result.rejectValue("email", "duplicate", e.getMessage());
            return "register";
        } catch (BadRequestException e) {
            result.rejectValue("password", "invalid", e.getMessage());
            return "register";
        }
        return "redirect:/login?registered";
    }
}
