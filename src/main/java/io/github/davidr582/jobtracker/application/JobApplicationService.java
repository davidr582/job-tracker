package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Geschäftslogik rund um Bewerbungen.
 *
 * <p>Der Service kennt weder HTTP noch JSON. Er arbeitet mit DTOs nach außen und
 * mit Entities nach innen. So lässt er sich später leicht testen und könnte auch
 * von einer Web-Oberfläche (Etappe 7) wiederverwendet werden.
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

    /**
     * Constructor Injection: Spring sieht, dass der Service ein Repository braucht,
     * und übergibt es beim Erzeugen automatisch. Bei nur einem Konstruktor ist
     * keine Annotation (@Autowired) nötig.
     */
    public JobApplicationService(JobApplicationRepository repository) {
        this.repository = repository;
    }

    public List<ApplicationResponse> findAll() {
        return repository.findAll().stream()
                .map(JobApplicationMapper::toResponse)
                .toList();
    }

    public ApplicationResponse findById(Long id) {
        return JobApplicationMapper.toResponse(getOrThrow(id));
    }

    @Transactional
    public ApplicationResponse create(CreateApplicationRequest request) {
        JobApplication saved = repository.save(JobApplicationMapper.toEntity(request));
        return JobApplicationMapper.toResponse(saved);
    }

    @Transactional
    public ApplicationResponse update(Long id, UpdateApplicationRequest request) {
        JobApplication entity = getOrThrow(id);
        JobApplicationMapper.updateEntity(entity, request);
        // Kein repository.save() nötig: Die Entity ist "managed". Hibernate merkt sich
        // Änderungen und schreibt sie am Ende der Transaktion selbst in die Datenbank
        // ("Dirty Checking").
        return JobApplicationMapper.toResponse(entity);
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
