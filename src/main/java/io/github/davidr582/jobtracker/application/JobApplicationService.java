package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.company.CompanyService;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Geschäftslogik rund um Bewerbungen.
 *
 * <p>Der Service kennt weder HTTP noch JSON. Er arbeitet mit DTOs nach außen und
 * mit Entities nach innen.
 *
 * <p>{@code @Transactional(readOnly = true)} auf Klassenebene: Jede Methode läuft
 * in einer lesenden Transaktion. Schreibende Methoden überschreiben das mit
 * {@code @Transactional}.
 */
@Service
@Transactional(readOnly = true)
public class JobApplicationService {

    private static final String RESOURCE_NAME = "Bewerbung";

    private final JobApplicationRepository repository;
    private final CompanyService companyService;
    private final Clock clock;

    public JobApplicationService(JobApplicationRepository repository, CompanyService companyService, Clock clock) {
        this.repository = repository;
        this.companyService = companyService;
        this.clock = clock;
    }

    /**
     * Gefilterte, seitenweise Liste. {@link Pageable} enthält Seitennummer,
     * Seitengröße und Sortierung, die Spring aus den URL-Parametern
     * {@code ?page=0&size=20&sort=appliedOn,desc} baut.
     */
    public Page<ApplicationResponse> findAll(ApplicationFilter filter, Pageable pageable) {
        return repository.findAll(JobApplicationSpecifications.matching(filter), pageable)
                .map(JobApplicationMapper::toResponse);
    }

    /** Bewerbungen einer Firma. 404, wenn es die Firma nicht gibt (statt einer leeren Liste). */
    public Page<ApplicationResponse> findByCompany(Long companyId, Pageable pageable) {
        companyService.getEntity(companyId);
        return findAll(ApplicationFilter.forCompany(companyId), pageable);
    }

    public ApplicationResponse findById(Long id) {
        return JobApplicationMapper.toResponse(getOrThrow(id));
    }

    @Transactional
    public ApplicationResponse create(CreateApplicationRequest request) {
        Company company = companyService.getEntity(request.companyId());
        JobApplication saved = repository.save(JobApplicationMapper.toEntity(request, company));
        return JobApplicationMapper.toResponse(saved);
    }

    @Transactional
    public ApplicationResponse update(Long id, UpdateApplicationRequest request) {
        JobApplication entity = getOrThrow(id);
        Company company = companyService.getEntity(request.companyId());
        JobApplicationMapper.updateEntity(entity, request, company);
        // saveAndFlush: Änderungen sofort in die Datenbank schreiben, damit
        // updatedAt in der Antwort schon den neuen Zeitstempel hat.
        return JobApplicationMapper.toResponse(repository.saveAndFlush(entity));
    }

    @Transactional
    public ApplicationResponse changeStatus(Long id, ApplicationStatus target) {
        JobApplication entity = getOrThrow(id);
        entity.changeStatus(target, LocalDate.now(clock));
        return JobApplicationMapper.toResponse(repository.saveAndFlush(entity));
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(getOrThrow(id));
    }

    private JobApplication getOrThrow(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
    }
}
