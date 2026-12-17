package io.github.davidr582.jobtracker.activity;

import io.github.davidr582.jobtracker.activity.dto.ActivityRequest;
import io.github.davidr582.jobtracker.activity.dto.ActivityResponse;
import io.github.davidr582.jobtracker.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Aktivitäten als verschachtelte Ressource unter ihrer Bewerbung:
 * {@code /api/applications/7/activities/3}.
 *
 * <p>Kein PUT: Ein Eintrag beschreibt etwas, das passiert ist. Vertippt? Löschen
 * und neu anlegen.
 */
@Tag(name = "Aktivitäten", description = "Anrufe, Mails, Nachfragen und Notizen zu einer Bewerbung")
@RestController
@RequestMapping("/api/applications/{applicationId}/activities")
public class ActivityController {

    private final ActivityService service;

    public ActivityController(ActivityService service) {
        this.service = service;
    }

    @Operation(summary = "Aktivitäten einer Bewerbung", description = "Neueste zuerst.")
    @ApiResponse(responseCode = "404", description = "Bewerbung existiert nicht")
    @GetMapping
    public List<ActivityResponse> findAll(@CurrentUserId Long userId, @PathVariable Long applicationId) {
        return service.findAll(userId, applicationId);
    }

    @Operation(summary = "Aktivität eintragen",
            description = "Anrufe, Mails und Nachfragen zählen für den Hinweis \"Nachfassen?\" als Bewegung, "
                    + "Notizen nicht.")
    @ApiResponse(responseCode = "201", description = "Angelegt")
    @ApiResponse(responseCode = "400", description = "Ungültige Eingabe, z. B. Datum in der Zukunft")
    @ApiResponse(responseCode = "404", description = "Bewerbung existiert nicht")
    @PostMapping
    public ResponseEntity<ActivityResponse> create(@CurrentUserId Long userId, @PathVariable Long applicationId,
                                                   @Valid @RequestBody ActivityRequest request) {
        ActivityResponse created = service.create(userId, applicationId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Aktivität löschen")
    @ApiResponse(responseCode = "204", description = "Gelöscht")
    @ApiResponse(responseCode = "404", description = "Bewerbung oder Aktivität existiert nicht")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUserId Long userId, @PathVariable Long applicationId,
                                       @PathVariable Long id) {
        service.delete(userId, applicationId, id);
        return ResponseEntity.noContent().build();
    }
}
