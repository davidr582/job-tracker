package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.security.AppUser;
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

    @ModelAttribute("currentUser")
    AppUser currentUser(@AuthenticationPrincipal AppUser user) {
        return user;
    }
}
