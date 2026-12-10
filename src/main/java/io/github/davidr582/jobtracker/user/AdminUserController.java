package io.github.davidr582.jobtracker.user;

import io.github.davidr582.jobtracker.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpunkte nur für Admins.
 *
 * <p>Hier steht KEINE Rollenprüfung. Die steckt zentral in der SecurityConfig
 * ({@code /api/admin/** → hasRole("ADMIN")}). Der Vorteil: Jeder neue Endpunkt unter
 * /api/admin ist automatisch geschützt, auch wenn man hier eine Annotation vergisst.
 */
@Tag(name = "Admin", description = "Nur mit der Rolle ADMIN")
@RestController
@RequestMapping("/api/admin")
public class AdminUserController {

    private final UserService service;

    public AdminUserController(UserService service) {
        this.service = service;
    }

    @Operation(summary = "Alle Nutzerkonten auflisten")
    @ApiResponse(responseCode = "200", description = "Liste aller Konten, ohne Passwörter")
    @ApiResponse(responseCode = "403", description = "Angemeldet, aber kein Admin")
    @GetMapping("/users")
    public List<UserResponse> findAllUsers() {
        return service.findAll();
    }
}
