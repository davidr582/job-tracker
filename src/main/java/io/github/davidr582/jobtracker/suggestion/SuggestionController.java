package io.github.davidr582.jobtracker.suggestion;

import io.github.davidr582.jobtracker.security.CurrentUserId;
import io.github.davidr582.jobtracker.suggestion.SuggestionService.SubmitResult;
import io.github.davidr582.jobtracker.suggestion.dto.SuggestionRequest;
import io.github.davidr582.jobtracker.suggestion.dto.SuggestionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * <pre>
 * POST /api/suggestions        Vorschlag einreichen      201 neu / 200 schon bekannt / 400
 * GET  /api/suggestions        Vorschläge auflisten      200   (nur mit Passwort-Anmeldung)
 * GET  /api/suggestions/{id}   ein Vorschlag             200 / 404
 * </pre>
 * Übernehmen und Verwerfen gibt es nur in der Weboberfläche: Das soll ein Mensch tun.
 */
@Tag(name = "Vorschläge aus Mails", description = "Für Agenten, die ein Postfach auswerten")
@RestController
@RequestMapping("/api/suggestions")
public class SuggestionController {

    private final SuggestionService service;

    public SuggestionController(SuggestionService service) {
        this.service = service;
    }

    @Operation(summary = "Vorschlag einreichen",
            description = "Idempotent über externalId: Dieselbe Mail ein zweites Mal einzureichen ändert nichts "
                    + "und liefert den vorhandenen Vorschlag mit 200. Geht mit einem API-Token mit Scope "
                    + "suggestions:write.")
    @ApiResponse(responseCode = "201", description = "Neuer Vorschlag angelegt")
    @ApiResponse(responseCode = "200", description = "Diese Mail war schon bekannt")
    @ApiResponse(responseCode = "400", description = "Ungültige Daten")
    @PostMapping
    public ResponseEntity<SuggestionResponse> submit(@CurrentUserId Long userId,
                                                     @Valid @RequestBody SuggestionRequest request) {
        SubmitResult result = service.submit(userId, request);
        if (!result.created()) {
            return ResponseEntity.ok(result.suggestion());
        }
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(result.suggestion().id())
                .toUri();
        return ResponseEntity.created(location).body(result.suggestion());
    }

    @Operation(summary = "Vorschläge auflisten", description = "Standard: nur die offenen.")
    @GetMapping
    public List<SuggestionResponse> findAll(@CurrentUserId Long userId,
                                            @RequestParam(defaultValue = "PENDING") SuggestionState state) {
        return service.findAll(userId, state);
    }

    @Operation(summary = "Einen Vorschlag lesen")
    @GetMapping("/{id}")
    public SuggestionResponse findById(@CurrentUserId Long userId, @PathVariable Long id) {
        return service.findById(userId, id);
    }
}
