package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.suggestion.SuggestionService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Stellt jeder Seite den angemeldeten Nutzer als {@code currentUser} zur Verfügung
 * (für die Navigation: "angemeldet als ...", Abmelden-Knopf). Ohne Anmeldung ist er
 * {@code null}.
 *
 * <p>{@code @ControllerAdvice} gilt für alle Controller, so muss nicht jeder
 * Controller das selbst tun.
 */
@ControllerAdvice(basePackageClasses = CurrentUserAdvice.class)
public class CurrentUserAdvice {

    private final SuggestionService suggestions;

    public CurrentUserAdvice(SuggestionService suggestions) {
        this.suggestions = suggestions;
    }

    @ModelAttribute("currentUser")
    AppUser currentUser(@AuthenticationPrincipal AppUser user) {
        return user;
    }

    /**
     * Zahl der offenen Vorschläge für das Abzeichen in der Navigation. Eine schnelle
     * Zählabfrage über einen Index (siehe V11), darum unbedenklich auf jeder Seite.
     */
    @ModelAttribute("pendingSuggestions")
    long pendingSuggestions(@AuthenticationPrincipal AppUser user) {
        return user == null ? 0 : suggestions.countPending(user.id());
    }
}
