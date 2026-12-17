package io.github.davidr582.jobtracker.activity;

import io.github.davidr582.jobtracker.activity.dto.ActivityRequest;
import io.github.davidr582.jobtracker.activity.dto.ActivityResponse;
import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Aktivitäten einer Bewerbung. Aufgebaut wie {@code InterviewService}: Jede Methode
 * lädt zuerst die Bewerbung über {@link JobApplicationService#getEntity}. Gehört sie
 * einem anderen Nutzer, endet die Anfrage dort mit 404.
 */
@Service
@Transactional(readOnly = true)
public class ActivityService {

    private static final String RESOURCE_NAME = "Aktivität";

    private final ActivityRepository repository;
    private final JobApplicationService applicationService;

    public ActivityService(ActivityRepository repository, JobApplicationService applicationService) {
        this.repository = repository;
        this.applicationService = applicationService;
    }

    public List<ActivityResponse> findAll(Long ownerId, Long applicationId) {
        applicationService.getEntity(ownerId, applicationId);
        return repository.findAllByApplicationIdOrderByOccurredOnDescIdDesc(applicationId).stream()
                .map(ActivityResponse::from)
                .toList();
    }

    @Transactional
    public ActivityResponse create(Long ownerId, Long applicationId, ActivityRequest request) {
        JobApplication application = applicationService.getEntity(ownerId, applicationId);
        Activity activity = new Activity(application, request.occurredOn(), request.type(), request.text().strip());
        return ActivityResponse.from(repository.save(activity));
    }

    @Transactional
    public void delete(Long ownerId, Long applicationId, Long id) {
        applicationService.getEntity(ownerId, applicationId);
        Activity activity = repository.findByIdAndApplicationId(id, applicationId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
        repository.delete(activity);
    }
}
