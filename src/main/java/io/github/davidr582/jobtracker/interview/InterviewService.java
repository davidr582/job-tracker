package io.github.davidr582.jobtracker.interview;

import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.interview.dto.InterviewRequest;
import io.github.davidr582.jobtracker.interview.dto.InterviewResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Interviews einer Bewerbung.
 *
 * <p>Jede Methode lädt ZUERST die Bewerbung über
 * {@link JobApplicationService#getEntity(Long, Long)}. Gehört sie einem anderen
 * Nutzer, endet die Anfrage dort mit 404. Erst danach wird das Interview gesucht,
 * und zwar nur innerhalb dieser Bewerbung.
 */
@Service
@Transactional(readOnly = true)
public class InterviewService {

    private static final String RESOURCE_NAME = "Interview";

    private final InterviewRepository repository;
    private final JobApplicationService applicationService;

    public InterviewService(InterviewRepository repository, JobApplicationService applicationService) {
        this.repository = repository;
        this.applicationService = applicationService;
    }

    public List<InterviewResponse> findAll(Long ownerId, Long applicationId) {
        applicationService.getEntity(ownerId, applicationId);
        return repository.findAllByApplicationIdOrderByScheduledAtAsc(applicationId).stream()
                .map(InterviewResponse::from)
                .toList();
    }

    public InterviewResponse findById(Long ownerId, Long applicationId, Long id) {
        return InterviewResponse.from(getOrThrow(ownerId, applicationId, id));
    }

    @Transactional
    public InterviewResponse create(Long ownerId, Long applicationId, InterviewRequest request) {
        JobApplication application = applicationService.getEntity(ownerId, applicationId);
        Interview interview = new Interview(application, request.scheduledAt().toInstant(), request.type(),
                request.location(), request.notes());
        return InterviewResponse.from(repository.save(interview));
    }

    @Transactional
    public InterviewResponse update(Long ownerId, Long applicationId, Long id, InterviewRequest request) {
        Interview interview = getOrThrow(ownerId, applicationId, id);
        interview.verifyVersion(request.version());
        interview.update(request.scheduledAt().toInstant(), request.type(), request.location(), request.notes());
        return InterviewResponse.from(repository.saveAndFlush(interview));
    }

    @Transactional
    public void delete(Long ownerId, Long applicationId, Long id) {
        repository.delete(getOrThrow(ownerId, applicationId, id));
    }

    private Interview getOrThrow(Long ownerId, Long applicationId, Long id) {
        applicationService.getEntity(ownerId, applicationId);
        return repository.findByIdAndApplicationId(id, applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
    }
}
