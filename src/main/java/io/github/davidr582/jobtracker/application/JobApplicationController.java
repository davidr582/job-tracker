package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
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
 * HTTP-Schnittstelle für Bewerbungen.
 *
 * <p>Der Controller ist bewusst "dünn": Er übersetzt nur zwischen HTTP und Service.
 * Keine Geschäftslogik, keine Datenbankzugriffe.
 *
 * <pre>
 * GET    /api/applications        alle Bewerbungen          200
 * GET    /api/applications/{id}   eine Bewerbung            200 / 404
 * POST   /api/applications        neue Bewerbung anlegen    201 / 400
 * PUT    /api/applications/{id}   Bewerbung ersetzen        200 / 400 / 404
 * DELETE /api/applications/{id}   Bewerbung löschen         204 / 404
 * </pre>
 */
@RestController
@RequestMapping("/api/applications")
public class JobApplicationController {

    private final JobApplicationService service;

    public JobApplicationController(JobApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<ApplicationResponse> findAll() {
        return service.findAll();
    }

    @GetMapping("/{id}")
    public ApplicationResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

    /**
     * 201 Created mit Location-Header, der auf die neue Ressource zeigt,
     * z. B. {@code Location: http://localhost:8080/api/applications/7}.
     */
    @PostMapping
    public ResponseEntity<ApplicationResponse> create(@Valid @RequestBody CreateApplicationRequest request) {
        ApplicationResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    public ApplicationResponse update(@PathVariable Long id,
                                      @Valid @RequestBody UpdateApplicationRequest request) {
        return service.update(id, request);
    }

    /** 204 No Content: erfolgreich, aber es gibt nichts zurückzugeben. */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
