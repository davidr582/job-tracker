package io.github.davidr582.jobtracker.application;

import static io.github.davidr582.jobtracker.security.WebMvcSecurityTestConfig.USER_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse.CompanySummary;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.security.WebMvcSecurityTestConfig;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/**
 * Controller-Tests: nur die Web-Schicht wird gestartet (Controller, JSON,
 * Validierung, GlobalExceptionHandler). Kein Service, keine Datenbank.
 *
 * <p>{@code @MockitoBean} ersetzt den echten Service im Spring-Kontext durch eine
 * Mockito-Attrappe. {@link MockMvcTester} schickt "simulierte" HTTP-Requests,
 * ohne dass ein echter Server läuft.
 */
@WebMvcTest({JobApplicationController.class, CompanyApplicationsController.class})
@Import(WebMvcSecurityTestConfig.class)
@ActiveProfiles("test")
class JobApplicationControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private JobApplicationService service;

    private static ApplicationResponse sampleResponse(long id, ApplicationStatus status) {
        return new ApplicationResponse(id, "Java Developer", new CompanySummary(1L, "ACME GmbH"), status,
                null, null, LocalDate.of(2026, 12, 1), null, List.of(), Instant.parse("2026-12-01T10:00:00Z"),
                Instant.parse("2026-12-01T10:00:00Z"), 0L);
    }

    @Test
    void create_validRequest_returns201WithLocationAndBody() {
        when(service.create(eq(USER_ID), any())).thenReturn(sampleResponse(5, ApplicationStatus.WISHLIST));

        assertThat(mvc.post().uri("/api/applications")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"position": "Java Developer", "companyId": 1}
                        """))
                .hasStatus(HttpStatus.CREATED)
                .hasHeader("Location", "http://localhost/api/applications/5")
                .bodyJson()
                .hasPathSatisfying("$.id", id -> assertThat(id).asNumber().isEqualTo(5))
                .hasPathSatisfying("$.company.name", name -> assertThat(name).asString().isEqualTo("ACME GmbH"))
                .hasPathSatisfying("$.appliedOn", date -> assertThat(date).asString().isEqualTo("2026-12-01"));

        verify(service).create(USER_ID, new CreateApplicationRequest("Java Developer", 1L, null, null, null, null, null, null));
    }

    @Test
    void create_invalidRequest_returns400WithFieldErrors() {
        assertThat(mvc.post().uri("/api/applications")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"position": "", "jobUrl": "kein link", "appliedOn": "2099-01-01"}
                        """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .hasPathSatisfying("$.title", t -> assertThat(t).asString().isEqualTo("Ungültige Eingabe"))
                .hasPathSatisfying("$.errors[*].field", fields -> assertThat(fields).asArray()
                        .containsExactlyInAnyOrder("position", "companyId", "jobUrl", "appliedOn"));

        // Ungültige Eingaben dürfen den Service gar nicht erst erreichen.
        verifyNoInteractions(service);
    }

    @Test
    void create_malformedJson_returns400() {
        assertThat(mvc.post().uri("/api/applications")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"position\": "))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    }

    @Test
    void findById_unknownId_returns404ProblemDetail() {
        when(service.findById(USER_ID, 99L)).thenThrow(new ResourceNotFoundException("Bewerbung", 99L));

        assertThat(mvc.get().uri("/api/applications/99"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .hasPathSatisfying("$.status", s -> assertThat(s).asNumber().isEqualTo(404))
                .hasPathSatisfying("$.detail", d -> assertThat(d).asString()
                        .isEqualTo("Bewerbung mit ID 99 wurde nicht gefunden"));
    }

    @Test
    void findById_nonNumericId_returns400() {
        assertThat(mvc.get().uri("/api/applications/abc")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void findAll_passesFiltersPagingAndSortingToService() {
        when(service.findAll(eq(USER_ID), any(), any())).thenReturn(
                new PageImpl<>(List.of(sampleResponse(1, ApplicationStatus.APPLIED)), PageRequest.of(1, 5), 6));

        assertThat(mvc.get().uri("/api/applications?status=APPLIED&companyId=3"
                + "&appliedFrom=2026-11-01&appliedTo=2026-11-30&page=1&size=5&sort=appliedOn,desc"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$.content[0].id", id -> assertThat(id).asNumber().isEqualTo(1))
                .hasPathSatisfying("$.page.totalElements", n -> assertThat(n).asNumber().isEqualTo(6))
                .hasPathSatisfying("$.page.number", n -> assertThat(n).asNumber().isEqualTo(1));

        ArgumentCaptor<ApplicationFilter> filter = ArgumentCaptor.forClass(ApplicationFilter.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findAll(eq(USER_ID), filter.capture(), pageable.capture());
        assertThat(filter.getValue()).isEqualTo(new ApplicationFilter(ApplicationStatus.APPLIED, 3L,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)));
        assertThat(pageable.getValue().getPageNumber()).isEqualTo(1);
        assertThat(pageable.getValue().getPageSize()).isEqualTo(5);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "appliedOn"));
    }

    @Test
    void findAll_withoutParameters_usesDefaultSortNewestFirst() {
        when(service.findAll(eq(USER_ID), any(), any())).thenReturn(new PageImpl<>(List.of()));

        assertThat(mvc.get().uri("/api/applications")).hasStatusOk();

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(service).findAll(eq(USER_ID), eq(new ApplicationFilter(null, null, null, null)), pageable.capture());
        assertThat(pageable.getValue().getPageSize()).isEqualTo(20);
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    @Test
    void changeStatus_forbiddenTransition_returns409WithAllowedStatuses() {
        when(service.changeStatus(USER_ID, 3L, ApplicationStatus.WISHLIST, null)).thenThrow(
                new InvalidStatusTransitionException(ApplicationStatus.APPLIED, ApplicationStatus.WISHLIST));

        assertThat(mvc.patch().uri("/api/applications/3/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"status": "WISHLIST"}
                        """))
                .hasStatus(HttpStatus.CONFLICT)
                .bodyJson()
                .hasPathSatisfying("$.title", t -> assertThat(t).asString().isEqualTo("Statuswechsel nicht erlaubt"))
                .hasPathSatisfying("$.currentStatus", s -> assertThat(s).asString().isEqualTo("APPLIED"))
                .hasPathSatisfying("$.allowedStatuses", s -> assertThat(s).asArray()
                        .containsExactlyInAnyOrder("SCREENING", "INTERVIEW", "OFFER", "REJECTED", "WITHDRAWN"));
    }

    @Test
    void changeStatus_missingStatus_returns400() {
        assertThat(mvc.patch().uri("/api/applications/3/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(service);
    }

    @Test
    void delete_returns204WithoutBody() {
        assertThat(mvc.delete().uri("/api/applications/3"))
                .hasStatus(HttpStatus.NO_CONTENT)
                .body().isEmpty();
        verify(service).delete(USER_ID, 3L);
    }

    /**
     * Sicherheit: Bei unerwarteten Fehlern darf die Antwort keine Interna verraten
     * (Exception-Text, Klassennamen, SQL ...). Ein Angreifer könnte daraus lernen.
     */
    @Test
    void unexpectedError_returns500WithoutLeakingDetails() {
        when(service.findById(USER_ID, 1L)).thenThrow(new IllegalStateException("geheimes Detail: SELECT * FROM job_application"));

        assertThat(mvc.get().uri("/api/applications/1"))
                .hasStatus(HttpStatus.INTERNAL_SERVER_ERROR)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyText()
                .contains("Ein unerwarteter Fehler ist aufgetreten.")
                .doesNotContain("geheim", "SELECT", "IllegalStateException");
    }

    @Test
    void findByCompany_unknownCompany_returns404() {
        when(service.findByCompany(eq(USER_ID), eq(99L), any())).thenThrow(new ResourceNotFoundException("Firma", 99L));

        assertThat(mvc.get().uri("/api/companies/99/applications"))
                .hasStatus(HttpStatus.NOT_FOUND);
    }
}
