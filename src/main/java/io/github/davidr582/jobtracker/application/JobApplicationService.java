package io.github.davidr582.jobtracker.application;

import static io.github.davidr582.jobtracker.application.JobApplicationSpecifications.matching;
import static io.github.davidr582.jobtracker.application.JobApplicationSpecifications.ownedBy;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.StatusChangeResponse;
import io.github.davidr582.jobtracker.application.dto.TagCountResponse;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.company.CompanyService;
import java.time.Clock;
import java.util.List;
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
 * <p>Jede Methode bekommt als ersten Parameter die ID des angemeldeten Nutzers
 * ({@code ownerId}) und sieht nur dessen Bewerbungen. Fremde Bewerbungen und Firmen
 * ergeben 404, als gäbe es sie nicht (Begründung im CompanyService).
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
    public Page<ApplicationResponse> findAll(Long ownerId, ApplicationFilter filter, Pageable pageable) {
        return repository.findAll(ownedBy(ownerId).and(matching(filter)), pageable)
                .map(JobApplicationMapper::toResponse);
    }

    /** Bewerbungen einer Firma. 404, wenn es die Firma (für diesen Nutzer) nicht gibt. */
    public Page<ApplicationResponse> findByCompany(Long ownerId, Long companyId, Pageable pageable) {
        companyService.getEntity(ownerId, companyId);
        return findAll(ownerId, ApplicationFilter.forCompany(companyId), pageable);
    }

    public ApplicationResponse findById(Long ownerId, Long id) {
        return JobApplicationMapper.toResponse(getEntity(ownerId, id));
    }

    @Transactional
    public ApplicationResponse create(Long ownerId, CreateApplicationRequest request) {
        // Die Firma wird nutzerbezogen geladen: Eine fremde companyId ergibt 404.
        // Der Besitzer der neuen Bewerbung kommt dann aus der Firma (siehe JobApplication).
        Company company = companyService.getEntity(ownerId, request.companyId());
        JobApplication saved = repository.save(JobApplicationMapper.toEntity(request, company));
        return JobApplicationMapper.toResponse(saved);
    }

    @Transactional
    public ApplicationResponse update(Long ownerId, Long id, UpdateApplicationRequest request) {
        JobApplication entity = getEntity(ownerId, id);
        entity.verifyVersion(request.version());
        Company company = companyService.getEntity(ownerId, request.companyId());
        JobApplicationMapper.updateEntity(entity, request, company);
        // saveAndFlush: Änderungen sofort in die Datenbank schreiben, damit
        // updatedAt in der Antwort schon den neuen Zeitstempel hat.
        return JobApplicationMapper.toResponse(repository.saveAndFlush(entity));
    }

    @Transactional
    public ApplicationResponse changeStatus(Long ownerId, Long id, ApplicationStatus target, Long expectedVersion) {
        JobApplication entity = getEntity(ownerId, id);
        entity.verifyVersion(expectedVersion);
        entity.changeStatus(target, clock);
        return JobApplicationMapper.toResponse(repository.saveAndFlush(entity));
    }

    /**
     * Macht den letzten Statuswechsel rückgängig (siehe {@link JobApplication#undoLastStatusChange}).
     *
     * @param expectedVersion die Version, die der Nutzer gesehen hat. Hat sich die
     *                        Bewerbung inzwischen geändert, gibt es 409 statt eines
     *                        Rückgängigmachens, das etwas anderes trifft als gedacht.
     */
    @Transactional
    public ApplicationResponse undoLastStatusChange(Long ownerId, Long id, Long expectedVersion) {
        JobApplication entity = getEntity(ownerId, id);
        entity.verifyVersion(expectedVersion);
        entity.undoLastStatusChange(clock);
        return JobApplicationMapper.toResponse(repository.saveAndFlush(entity));
    }

    /**
     * Die Statushistorie, älteste zuerst. Die Liste ist LAZY und wird hier, noch in
     * der Transaktion, mit einer einzigen Abfrage nachgeladen.
     */
    public List<StatusChangeResponse> history(Long ownerId, Long id) {
        return getEntity(ownerId, id).getStatusChanges().stream()
                .map(StatusChangeResponse::from)
                .toList();
    }

    public List<TagCountResponse> tags(Long ownerId) {
        return repository.countTagsByOwner(ownerId).stream()
                .map(usage -> new TagCountResponse(usage.getName(), usage.getCount()))
                .toList();
    }

    @Transactional
    public void delete(Long ownerId, Long id) {
        repository.delete(getEntity(ownerId, id));
    }

    /**
     * Für andere Services (z. B. Interviews), die eine Bewerbung als Entity brauchen.
     * Wirft 404, wenn es sie nicht gibt ODER sie einem anderen Nutzer gehört.
     */
    public JobApplication getEntity(Long ownerId, Long id) {
        return repository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
    }
}
