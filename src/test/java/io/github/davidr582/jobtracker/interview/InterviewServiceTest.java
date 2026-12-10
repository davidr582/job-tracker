package io.github.davidr582.jobtracker.interview;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.common.VersionConflictException;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.interview.dto.InterviewRequest;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class InterviewServiceTest {

    private static final long OWNER = 7L;
    private static final OffsetDateTime TEN_O_CLOCK_BERLIN = OffsetDateTime.parse("2026-12-15T10:00:00+01:00");

    @Mock
    private InterviewRepository repository;

    @Mock
    private JobApplicationService applicationService;

    @InjectMocks
    private InterviewService service;

    private final JobApplication application = new JobApplication(
            "Dev", new Company(OWNER, "ACME GmbH", null, null), ApplicationStatus.INTERVIEW, null, null, null);

    @Test
    void create_storesTimeInUtc() {
        when(applicationService.getEntity(OWNER, 3L)).thenReturn(application);
        when(repository.save(any(Interview.class))).thenAnswer(call -> call.getArgument(0));

        var response = service.create(OWNER, 3L,
                new InterviewRequest(TEN_O_CLOCK_BERLIN, InterviewType.VIDEO, "Teams", null, null));

        ArgumentCaptor<Interview> saved = ArgumentCaptor.forClass(Interview.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getApplication()).isSameAs(application);
        // 10 Uhr in Berlin (UTC+1) ist 9 Uhr UTC
        assertThat(response.scheduledAt()).isEqualTo(Instant.parse("2026-12-15T09:00:00Z"));
    }

    @Test
    void create_foreignApplication_throwsNotFoundAndSavesNothing() {
        when(applicationService.getEntity(OWNER, 99L)).thenThrow(new ResourceNotFoundException("Bewerbung", 99L));

        assertThatThrownBy(() -> service.create(OWNER, 99L,
                new InterviewRequest(TEN_O_CLOCK_BERLIN, InterviewType.PHONE, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void findById_interviewOfOtherApplication_throwsNotFound() {
        when(applicationService.getEntity(OWNER, 3L)).thenReturn(application);
        when(repository.findByIdAndApplicationId(5L, 3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(OWNER, 3L, 5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Interview mit ID 5 wurde nicht gefunden");
    }

    @Test
    void update_replacesFields() {
        Interview interview = new Interview(application, Instant.parse("2026-12-01T09:00:00Z"),
                InterviewType.PHONE, "alt", "alt");
        when(applicationService.getEntity(OWNER, 3L)).thenReturn(application);
        when(repository.findByIdAndApplicationId(5L, 3L)).thenReturn(Optional.of(interview));
        when(repository.saveAndFlush(interview)).thenReturn(interview);

        var response = service.update(OWNER, 3L, 5L,
                new InterviewRequest(TEN_O_CLOCK_BERLIN, InterviewType.ON_SITE, "Leipzig", null, null));

        assertThat(response.type()).isEqualTo(InterviewType.ON_SITE);
        assertThat(response.location()).isEqualTo("Leipzig");
        assertThat(response.notes()).isNull();
    }

    @Test
    void update_staleVersion_throwsConflict() {
        Interview interview = new Interview(application, Instant.now(), InterviewType.PHONE, null, null);
        ReflectionTestUtils.setField(interview, "version", 2L);
        when(applicationService.getEntity(OWNER, 3L)).thenReturn(application);
        when(repository.findByIdAndApplicationId(5L, 3L)).thenReturn(Optional.of(interview));

        assertThatThrownBy(() -> service.update(OWNER, 3L, 5L,
                new InterviewRequest(TEN_O_CLOCK_BERLIN, InterviewType.PHONE, null, null, 1L)))
                .isInstanceOf(VersionConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }
}
