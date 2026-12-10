package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.ChangeStatusRequest;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.StatusChangeResponse;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import io.github.davidr582.jobtracker.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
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
 * POST   /api/applications/{id}/status/undo  letzten Wechsel zurück  200 / 404 / 409
 * DELETE /api/applications/{id}         Bewerbung löschen         204 / 404
 * </pre>
 */
@Tag(name = "Bewerbungen", description = "Bewerbungen anlegen, filtern, ändern und den Status wechseln")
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
    @Operation(summary = "Bewerbungen auflisten",
            description = "Optional gefiltert, seitenweise und sortierbar (z. B. sort=appliedOn,desc). "
                    + "Standard: neueste zuerst, 20 pro Seite, höchstens 100.")
    @GetMapping
    public PagedModel<ApplicationResponse> findAll(
            @CurrentUserId Long userId,
            @Parameter(description = "Nur Bewerbungen mit diesem Status")
            @RequestParam(required = false) ApplicationStatus status,
            @Parameter(description = "Nur Bewerbungen dieser Firma")
            @RequestParam(required = false) Long companyId,
            @Parameter(description = "Beworben ab (einschließlich), Format JJJJ-MM-TT")
            @RequestParam(required = false) LocalDate appliedFrom,
            @Parameter(description = "Beworben bis (einschließlich), Format JJJJ-MM-TT")
            @RequestParam(required = false) LocalDate appliedTo,
            @Parameter(description = "Nur Bewerbungen aus dieser Quelle")
            @RequestParam(required = false) ApplicationSource source,
            @Parameter(description = "Nur Bewerbungen mit diesem Tag, z. B. remote")
            @RequestParam(required = false) String tag,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        ApplicationFilter filter = new ApplicationFilter(status, companyId, appliedFrom, appliedTo, source, tag);
        return new PagedModel<>(service.findAll(userId, filter, pageable));
    }

    @Operation(summary = "Eine Bewerbung lesen")
    @ApiResponse(responseCode = "200", description = "Gefunden")
    @ApiResponse(responseCode = "404", description = "Bewerbung existiert nicht")
    @GetMapping("/{id}")
    public ApplicationResponse findById(@CurrentUserId Long userId, @PathVariable Long id) {
        return service.findById(userId, id);
    }

    @Operation(summary = "Bewerbung anlegen",
            description = "Ohne Status wird WISHLIST verwendet. Die Antwort enthält einen "
                    + "Location-Header mit der URL der neuen Bewerbung.")
    @ApiResponse(responseCode = "201", description = "Angelegt")
    @ApiResponse(responseCode = "400", description = "Ungültige Eingabe, Details im Feld errors")
    @ApiResponse(responseCode = "404", description = "Firma existiert nicht")
    @PostMapping
    public ResponseEntity<ApplicationResponse> create(@CurrentUserId Long userId,
                                                      @Valid @RequestBody CreateApplicationRequest request) {
        ApplicationResponse created = service.create(userId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Bewerbung ersetzen",
            description = "Ersetzt alle Felder außer dem Status. Fehlende Felder werden geleert.")
    @PutMapping("/{id}")
    public ApplicationResponse update(@CurrentUserId Long userId, @PathVariable Long id,
                                      @Valid @RequestBody UpdateApplicationRequest request) {
        return service.update(userId, id, request);
    }

    /**
     * PATCH statt PUT: Es wird nur ein Teil der Ressource geändert. Der Status hat
     * einen eigenen Endpunkt, weil für ihn besondere Regeln gelten (409 bei
     * verbotenen Übergängen).
     */
    @Operation(summary = "Status wechseln",
            description = "Nur erlaubte Übergänge, z. B. APPLIED → INTERVIEW. "
                    + "WISHLIST → APPLIED setzt appliedOn auf heute, falls leer.")
    @ApiResponse(responseCode = "200", description = "Status gewechselt (oder unverändert)")
    @ApiResponse(responseCode = "409", description = "Übergang nicht erlaubt, erlaubte Ziele in allowedStatuses")
    @PatchMapping("/{id}/status")
    public ApplicationResponse changeStatus(@CurrentUserId Long userId, @PathVariable Long id,
                                            @Valid @RequestBody ChangeStatusRequest request) {
        return service.changeStatus(userId, id, request.status(), request.version());
    }

    /**
     * POST statt DELETE: Es wird zwar ein Historien-Eintrag gelöscht, aber vor allem
     * eine Aktion ausgelöst, die auch den Status der Bewerbung ändert.
     */
    @Operation(summary = "Letzten Statuswechsel rückgängig machen",
            description = "Entfernt den letzten Eintrag der Historie und stellt dessen Ausgangsstatus wieder her. "
                    + "Mit version gibt es 409, falls sich die Bewerbung inzwischen geändert hat.")
    @ApiResponse(responseCode = "200", description = "Rückgängig gemacht")
    @ApiResponse(responseCode = "409", description = "Keine Historie oder veraltete Version")
    @PostMapping("/{id}/status/undo")
    public ApplicationResponse undoLastStatusChange(@CurrentUserId Long userId, @PathVariable Long id,
            @Parameter(description = "Erwartete Version (optional)")
            @RequestParam(required = false) Long version) {
        return service.undoLastStatusChange(userId, id, version);
    }

    @Operation(summary = "Statushistorie einer Bewerbung", description = "Alle Statuswechsel, älteste zuerst.")
    @ApiResponse(responseCode = "200", description = "Gefunden (Liste kann leer sein)")
    @ApiResponse(responseCode = "404", description = "Bewerbung existiert nicht")
    @GetMapping("/{id}/history")
    public List<StatusChangeResponse> history(@CurrentUserId Long userId, @PathVariable Long id) {
        return service.history(userId, id);
    }

    @Operation(summary = "Bewerbung löschen")
    @ApiResponse(responseCode = "204", description = "Gelöscht")
    @ApiResponse(responseCode = "404", description = "Bewerbung existiert nicht")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUserId Long userId, @PathVariable Long id) {
        service.delete(userId, id);
        return ResponseEntity.noContent().build();
    }
}
