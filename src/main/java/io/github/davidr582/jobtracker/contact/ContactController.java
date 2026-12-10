package io.github.davidr582.jobtracker.contact;

import io.github.davidr582.jobtracker.contact.dto.ContactRequest;
import io.github.davidr582.jobtracker.contact.dto.ContactResponse;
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

@Tag(name = "Kontakte", description = "Ansprechpartner bei einer Firma")
@RestController
@RequestMapping("/api/companies/{companyId}/contacts")
public class ContactController {

    private final ContactService service;

    public ContactController(ContactService service) {
        this.service = service;
    }

    @Operation(summary = "Kontakte einer Firma", description = "Alphabetisch nach Name.")
    @ApiResponse(responseCode = "404", description = "Firma existiert nicht")
    @GetMapping
    public List<ContactResponse> findAll(@CurrentUserId Long userId, @PathVariable Long companyId) {
        return service.findAll(userId, companyId);
    }

    @Operation(summary = "Einen Kontakt lesen")
    @GetMapping("/{id}")
    public ContactResponse findById(@CurrentUserId Long userId, @PathVariable Long companyId,
                                    @PathVariable Long id) {
        return service.findById(userId, companyId, id);
    }

    @Operation(summary = "Kontakt anlegen")
    @ApiResponse(responseCode = "201", description = "Angelegt")
    @PostMapping
    public ResponseEntity<ContactResponse> create(@CurrentUserId Long userId, @PathVariable Long companyId,
                                                  @Valid @RequestBody ContactRequest request) {
        ContactResponse created = service.create(userId, companyId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Kontakt ersetzen")
    @ApiResponse(responseCode = "409", description = "Zwischenzeitlich geändert (version passt nicht)")
    @PutMapping("/{id}")
    public ContactResponse update(@CurrentUserId Long userId, @PathVariable Long companyId,
                                  @PathVariable Long id, @Valid @RequestBody ContactRequest request) {
        return service.update(userId, companyId, id, request);
    }

    @Operation(summary = "Kontakt löschen")
    @ApiResponse(responseCode = "204", description = "Gelöscht")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@CurrentUserId Long userId, @PathVariable Long companyId,
                                       @PathVariable Long id) {
        service.delete(userId, companyId, id);
        return ResponseEntity.noContent().build();
    }
}
