package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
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
@RestController
public class CompanyApplicationsController {

    private final JobApplicationService service;

    public CompanyApplicationsController(JobApplicationService service) {
        this.service = service;
    }

    @GetMapping("/api/companies/{companyId}/applications")
    public PagedModel<ApplicationResponse> findByCompany(
            @PathVariable Long companyId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return new PagedModel<>(service.findByCompany(companyId, pageable));
    }
}
