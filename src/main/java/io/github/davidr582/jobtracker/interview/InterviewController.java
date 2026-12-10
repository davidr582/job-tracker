package io.github.davidr582.jobtracker.interview;

import io.github.davidr582.jobtracker.interview.dto.InterviewRequest;
import io.github.davidr582.jobtracker.interview.dto.InterviewResponse;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Interviews hängen in der URL unter ihrer Bewerbung ("verschachtelte Ressource"):
 * {@code /api/applications/7/interviews/3}. Die URL zeigt so schon, wozu ein
 * Interview gehört.
 */
@Tag(name = "Interviews", description = "Gesprächstermine einer Bewerbung")
@RestController
@RequestMapping("/api/applications/{applicationId}/interviews")
public class InterviewController {

    private final InterviewService service;

    public InterviewController(InterviewService service) {
        this.service = service;
    }

    @Operation(summary = "Interviews einer Bewerbung", description = "Nach Termin sortiert, frühester zuerst.")
    @ApiResponse(responseCode = "404", description = "Bewerbung existiert nicht")
    @GetMapping
    public List<InterviewResponse> findAll(@CurrentUserId Long userId, @PathVariable Long applicationId) {
        return service.findAll(userId, applicationId);
    }

    @Operation(summary = "Ein Interview lesen")
    @ApiResponse(responseCode = "404", description = "Bewerbung oder Interview existiert nicht")
    @GetMapping("/{id}")
    public InterviewResponse findById(@CurrentUserId Long userId, @PathVariable Long applicationId,
                                      @PathVariable Long id) {
        return service.findById(userId, applicationId, id);
    }

    @Operation(summary = "Interview anlegen")
    @ApiResponse(responseCode = "201", description = "Angelegt")
    @ApiResponse(responseCode = "400", description = "Ungültige Eingabe")
    @ApiResponse(responseCode = "404", description = "Bewerbung existiert nicht")
    @PostMapping
    public ResponseEntity<InterviewResponse> create(@CurrentUserId Long userId, @PathVariable Long applicationId,
                                                    @Valid @RequestBody InterviewRequest request) {
        InterviewResponse created = service.create(userId, applicationId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Interview ersetzen")
    @ApiResponse(responseCode = "409", description = "Zwischenzeitlich geändert (version passt nicht)")
    @PutMapping("/{id}")
    public InterviewResponse update(@CurrentUserId Long userId, @PathVariable Long applicationId,
                                    @PathVariable Long id, @Valid @RequestBody InterviewRequest request) {
        return service.update(userId, applicationId, id, request);
    }

    @Operation(summary = "Interview löschen")
    @ApiResponse(responseCode = "204", description = "Gelöscht")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUserId Long userId, @PathVariable Long applicationId,
                                       @PathVariable Long id) {
        service.delete(userId, applicationId, id);
        return ResponseEntity.noContent().build();
    }
}
