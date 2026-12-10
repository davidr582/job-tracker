package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.ChangeStatusRequest;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * HTTP-Schnittstelle für Bewerbungen.
 *
 * <pre>
 * GET    /api/applications              Liste (Filter + Paging)   200
 * GET    /api/applications/{id}         eine Bewerbung            200 / 404
 * POST   /api/applications              neue Bewerbung            201 / 400 / 404 (Firma)
 * PUT    /api/applications/{id}         Bewerbung ersetzen        200 / 400 / 404
 * PATCH  /api/applications/{id}/status  Status wechseln           200 / 400 / 404 / 409
 * DELETE /api/applications/{id}         Bewerbung löschen         204 / 404
 * </pre>
 */
@RestController
@RequestMapping("/api/applications")
public class JobApplicationController {

    private final JobApplicationService service;

    public JobApplicationController(JobApplicationService service) {
        this.service = service;
    }

    /**
     * Beispiel: {@code GET /api/applications?status=APPLIED&appliedFrom=2026-11-01&page=0&size=10&sort=appliedOn,desc}
     *
     * <p>Rückgabe als {@link PagedModel}: ein stabiles JSON-Format mit "content"
     * (die Einträge) und "page" (Seitennummer, Größe, Gesamtanzahl).
     */
    @GetMapping
    public PagedModel<ApplicationResponse> findAll(
            @RequestParam(required = false) ApplicationStatus status,
            @RequestParam(required = false) Long companyId,
            @RequestParam(required = false) LocalDate appliedFrom,
            @RequestParam(required = false) LocalDate appliedTo,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        ApplicationFilter filter = new ApplicationFilter(status, companyId, appliedFrom, appliedTo);
        return new PagedModel<>(service.findAll(filter, pageable));
    }

    @GetMapping("/{id}")
    public ApplicationResponse findById(@PathVariable Long id) {
        return service.findById(id);
    }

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

    /**
     * PATCH statt PUT: Es wird nur ein Teil der Ressource geändert. Der Status hat
     * einen eigenen Endpunkt, weil für ihn besondere Regeln gelten (409 bei
     * verbotenen Übergängen).
     */
    @PatchMapping("/{id}/status")
    public ApplicationResponse changeStatus(@PathVariable Long id,
                                            @Valid @RequestBody ChangeStatusRequest request) {
        return service.changeStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
