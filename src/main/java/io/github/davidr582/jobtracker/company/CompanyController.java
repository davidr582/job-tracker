package io.github.davidr582.jobtracker.company;

import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.company.dto.CompanyResponse;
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
 * <pre>
 * GET    /api/companies                    alle Firmen (nach Name sortiert)  200
 * GET    /api/companies/{id}               eine Firma                        200 / 404
 * POST   /api/companies                    Firma anlegen                     201 / 400 / 409
 * PUT    /api/companies/{id}               Firma ersetzen                    200 / 400 / 404 / 409
 * DELETE /api/companies/{id}               Firma löschen                     204 / 404 / 409
 * GET    /api/companies/{id}/applications  → CompanyApplicationsController
 * </pre>
 */
@Tag(name = "Firmen", description = "Firmen verwalten, bei denen man sich bewirbt")
@RestController
@RequestMapping("/api/companies")
public class CompanyController {

    private final CompanyService service;

    public CompanyController(CompanyService service) {
        this.service = service;
    }

    @Operation(summary = "Alle Firmen auflisten", description = "Alphabetisch nach Name sortiert.")
    @GetMapping
    public List<CompanyResponse> findAll(@CurrentUserId Long userId) {
        return service.findAll(userId);
    }

    @Operation(summary = "Eine Firma lesen")
    @ApiResponse(responseCode = "200", description = "Gefunden")
    @ApiResponse(responseCode = "404", description = "Firma existiert nicht")
    @GetMapping("/{id}")
    public CompanyResponse findById(@CurrentUserId Long userId, @PathVariable Long id) {
        return service.findById(userId, id);
    }

    @Operation(summary = "Firma anlegen")
    @ApiResponse(responseCode = "201", description = "Angelegt")
    @ApiResponse(responseCode = "409", description = "Name existiert bereits (Groß-/Kleinschreibung egal)")
    @PostMapping
    public ResponseEntity<CompanyResponse> create(@CurrentUserId Long userId,
                                                  @Valid @RequestBody CompanyRequest request) {
        CompanyResponse created = service.create(userId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Firma ersetzen")
    @ApiResponse(responseCode = "200", description = "Geändert")
    @ApiResponse(responseCode = "409", description = "Name gehört bereits einer anderen Firma")
    @PutMapping("/{id}")
    public CompanyResponse update(@CurrentUserId Long userId, @PathVariable Long id,
                                  @Valid @RequestBody CompanyRequest request) {
        return service.update(userId, id, request);
    }

    @Operation(summary = "Firma löschen", description = "Nur möglich, wenn keine Bewerbungen mehr auf sie zeigen.")
    @ApiResponse(responseCode = "204", description = "Gelöscht")
    @ApiResponse(responseCode = "409", description = "Firma hat noch Bewerbungen")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUserId Long userId, @PathVariable Long id) {
        service.delete(userId, id);
        return ResponseEntity.noContent().build();
    }
}
