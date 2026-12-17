package io.github.davidr582.jobtracker.auth;

import io.github.davidr582.jobtracker.auth.dto.LoginRequest;
import io.github.davidr582.jobtracker.auth.dto.RegisterRequest;
import io.github.davidr582.jobtracker.auth.dto.TokenResponse;
import io.github.davidr582.jobtracker.security.CurrentUserId;
import io.github.davidr582.jobtracker.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Anmeldung", description = "Konto anlegen, einloggen und Token holen")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Neues Konto anlegen (Rolle USER)")
    @SecurityRequirements // leer = ohne Token erreichbar (Schloss-Symbol in Swagger fällt weg)
    public UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    @Operation(summary = "Einloggen und ein JWT erhalten")
    @SecurityRequirements
    @ApiResponse(responseCode = "401", description = "E-Mail oder Passwort falsch")
    @ApiResponse(responseCode = "429", description = "Zu viele Fehlversuche, Header Retry-After nennt die Sekunden")
    public TokenResponse login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return authService.login(request, http.getRemoteAddr());
    }

    @GetMapping("/me")
    @Operation(summary = "Das eigene Konto anzeigen")
    public UserResponse me(@CurrentUserId Long userId) {
        return authService.me(userId);
    }
}
