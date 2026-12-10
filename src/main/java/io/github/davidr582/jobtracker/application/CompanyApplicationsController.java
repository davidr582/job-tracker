package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.data.web.PagedModel;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * {@code GET /api/companies/{id}/applications}: alle Bewerbungen einer Firma.
 *
 * <p>Die URL gehört zwar unter /api/companies, der Code aber hierher ins Paket
 * "application". So zeigen die Abhängigkeiten nur in eine Richtung
 * (application → company), und das Firmen-Paket muss nichts von Bewerbungen wissen.
 */
@Tag(name = "Firmen")
@RestController
public class CompanyApplicationsController {

    private final JobApplicationService service;

    public CompanyApplicationsController(JobApplicationService service) {
        this.service = service;
    }

    @Operation(summary = "Bewerbungen einer Firma auflisten")
    @ApiResponse(responseCode = "200", description = "Gefunden (Liste kann leer sein)")
    @ApiResponse(responseCode = "404", description = "Firma existiert nicht")
    @GetMapping("/api/companies/{companyId}/applications")
    public PagedModel<ApplicationResponse> findByCompany(
            @CurrentUserId Long userId,
            @PathVariable Long companyId,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return new PagedModel<>(service.findByCompany(userId, companyId, pageable));
    }
}
