package io.github.davidr582.jobtracker.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.company.CompanyService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

/**
 * Service-Tests mit Mockito: Der Service wird OHNE Spring und OHNE Datenbank getestet.
 *
 * <ul>
 *   <li>{@code @Mock} erzeugt eine Attrappe. Sie tut von sich aus nichts und
 *       liefert null/leere Werte.</li>
 *   <li>{@code when(...).thenReturn(...)} legt fest, was die Attrappe zurückgibt
 *       ("Stubbing").</li>
 *   <li>{@code verify(...)} prüft hinterher, ob und wie sie aufgerufen wurde.</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
class JobApplicationServiceTest {

    /** Eine feste Uhr: Der Test liefert an jedem Tag dasselbe Ergebnis. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-10T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    @Mock
    private JobApplicationRepository repository;

    @Mock
    private CompanyService companyService;

    private JobApplicationService service;

    /** Der angemeldete Nutzer in allen Tests. */
    private static final long OWNER = 7L;

    private final Company company = new Company(OWNER, "ACME GmbH", null, null);

    @BeforeEach
    void setUp() {
        // Constructor Injection zahlt sich aus: Wir können den Service einfach selbst bauen.
        service = new JobApplicationService(repository, companyService, CLOCK);
    }

    @Test
    void findById_unknownId_throwsNotFound() {
        when(repository.findByIdAndOwnerId(42L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(OWNER, 42L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Bewerbung mit ID 42 wurde nicht gefunden");
    }

    @Test
    void create_withoutStatus_savesWishlistApplicationForCompany() {
        when(companyService.getEntity(OWNER, 1L)).thenReturn(company);
        // save() soll einfach das übergebene Objekt zurückgeben, wie die echte Datenbank.
        when(repository.save(any(JobApplication.class))).thenAnswer(call -> call.getArgument(0));
        var request = new CreateApplicationRequest("  Java Developer ", 1L, null, ApplicationSource.LINKEDIN,
                null, null, null, Set.of(" Remote ", "JAVA", "java"));

        ApplicationResponse response = service.create(OWNER, request);

        // ArgumentCaptor fängt das Objekt auf, das der Service an save() übergeben hat.
        ArgumentCaptor<JobApplication> saved = ArgumentCaptor.forClass(JobApplication.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(ApplicationStatus.WISHLIST);
        assertThat(saved.getValue().getPosition()).isEqualTo("Java Developer");
        assertThat(saved.getValue().getCompany()).isSameAs(company);
        assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER);
        assertThat(saved.getValue().getSource()).isEqualTo(ApplicationSource.LINKEDIN);
        // Tags vereinheitlicht: klein, ohne Leerzeichen, ohne Doppelte, sortiert
        assertThat(response.tags()).containsExactly("java", "remote");
        assertThat(response.company().name()).isEqualTo("ACME GmbH");
    }

    @Test
    void create_unknownCompany_throwsAndSavesNothing() {
        when(companyService.getEntity(OWNER, 99L)).thenThrow(new ResourceNotFoundException("Firma", 99L));
        var request = new CreateApplicationRequest("Dev", 99L, null, null, null, null, null, null);

        assertThatThrownBy(() -> service.create(OWNER, request)).isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void update_replacesFieldsAndCompanyButNotStatus() {
        var application = new JobApplication("Alt", company, ApplicationStatus.INTERVIEW, "https://alt.example",
                TODAY.minusDays(9), "alte Notiz");
        var newCompany = new Company(OWNER, "Neu AG", null, null);
        when(repository.findByIdAndOwnerId(7L, OWNER)).thenReturn(Optional.of(application));
        when(companyService.getEntity(OWNER, 2L)).thenReturn(newCompany);
        when(repository.saveAndFlush(application)).thenReturn(application);

        ApplicationResponse response = service.update(OWNER, 7L,
                new UpdateApplicationRequest("  Neu  ", 2L, null, null, TODAY.minusDays(1), null, null, null));

        assertThat(response.position()).isEqualTo("Neu");
        assertThat(response.company().name()).isEqualTo("Neu AG");
        assertThat(response.jobUrl()).isNull();   // PUT ersetzt komplett: fehlende Felder werden leer
        assertThat(response.notes()).isNull();
        assertThat(response.appliedOn()).isEqualTo(TODAY.minusDays(1));
        assertThat(response.status()).isEqualTo(ApplicationStatus.INTERVIEW);   // Status nur per PATCH
    }

    @Test
    void changeStatus_toApplied_usesClockForAppliedOn() {
        var application = new JobApplication("Dev", company, ApplicationStatus.WISHLIST, null, null, null);
        when(repository.findByIdAndOwnerId(7L, OWNER)).thenReturn(Optional.of(application));
        when(repository.saveAndFlush(application)).thenReturn(application);

        ApplicationResponse response = service.changeStatus(OWNER, 7L, ApplicationStatus.APPLIED, null);

        assertThat(response.status()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(response.appliedOn()).isEqualTo(TODAY);
    }

    @Test
    void changeStatus_forbidden_throwsAndSavesNothing() {
        var application = new JobApplication("Dev", company, ApplicationStatus.ACCEPTED, null, TODAY, null);
        when(repository.findByIdAndOwnerId(7L, OWNER)).thenReturn(Optional.of(application));

        assertThatThrownBy(() -> service.changeStatus(OWNER, 7L, ApplicationStatus.REJECTED, null))
                .isInstanceOf(InvalidStatusTransitionException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByCompany_unknownCompany_throwsWithoutQueryingApplications() {
        when(companyService.getEntity(OWNER, 99L)).thenThrow(new ResourceNotFoundException("Firma", 99L));

        assertThatThrownBy(() -> service.findByCompany(OWNER, 99L, Pageable.unpaged()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(repository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void delete_unknownId_throwsAndDeletesNothing() {
        when(repository.findByIdAndOwnerId(5L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(OWNER, 5L)).isInstanceOf(ResourceNotFoundException.class);
        // any(JobApplication.class) statt any(): Das Repository hat zwei delete()-Methoden
        // (Entity und DeleteSpecification), any() allein wäre mehrdeutig.
        verify(repository, never()).delete(any(JobApplication.class));
    }
}
