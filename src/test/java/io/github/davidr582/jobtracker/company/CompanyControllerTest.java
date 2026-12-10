package io.github.davidr582.jobtracker.company;

import static org.assertj.core.api.Assertions.assertThat;
import static io.github.davidr582.jobtracker.security.WebMvcSecurityTestConfig.USER_ID;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.company.dto.CompanyResponse;
import io.github.davidr582.jobtracker.security.WebMvcSecurityTestConfig;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@WebMvcTest(CompanyController.class)
@Import(WebMvcSecurityTestConfig.class)
@ActiveProfiles("test")
class CompanyControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private CompanyService service;

    private static final CompanyResponse ACME = new CompanyResponse(1L, "ACME GmbH", null, "Berlin",
            Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:00:00Z"), 0L);

    @Test
    void findAll_returnsJsonArray() {
        when(service.findAll(USER_ID)).thenReturn(List.of(ACME));

        assertThat(mvc.get().uri("/api/companies"))
                .hasStatusOk()
                .bodyJson()
                .hasPathSatisfying("$[0].name", n -> assertThat(n).asString().isEqualTo("ACME GmbH"));
    }

    @Test
    void create_validRequest_returns201() {
        when(service.create(eq(USER_ID), any())).thenReturn(ACME);

        assertThat(mvc.post().uri("/api/companies")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "ACME GmbH", "location": "Berlin"}
                        """))
                .hasStatus(HttpStatus.CREATED)
                .hasHeader("Location", "http://localhost/api/companies/1");
    }

    @Test
    void create_blankNameAndInvalidUrl_returns400() {
        assertThat(mvc.post().uri("/api/companies")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": " ", "website": "keine url"}
                        """))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .hasPathSatisfying("$.errors[*].field", f -> assertThat(f).asArray()
                        .containsExactlyInAnyOrder("name", "website"));
    }

    @Test
    void create_duplicateName_returns409() {
        when(service.create(eq(USER_ID), any())).thenThrow(new ConflictException("Eine Firma mit dem Namen 'ACME GmbH' existiert bereits"));

        assertThat(mvc.post().uri("/api/companies")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "ACME GmbH"}
                        """))
                .hasStatus(HttpStatus.CONFLICT)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson()
                .hasPathSatisfying("$.title", t -> assertThat(t).asString().isEqualTo("Konflikt"));
    }

    @Test
    void delete_companyWithApplications_returns409() {
        // Für void-Methoden heißt es doThrow(...).when(mock).methode(...)
        doThrow(new ConflictException("Firma hat noch Bewerbungen")).when(service).delete(USER_ID, 1L);

        assertThat(mvc.delete().uri("/api/companies/1")).hasStatus(HttpStatus.CONFLICT);
    }
}
