package io.github.davidr582.jobtracker.contact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.common.VersionConflictException;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.contact.dto.ContactRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ContactServiceTest {

    private static final long OWNER = 7L;

    @Mock
    private ContactRepository repository;

    @Mock
    private CompanyService companyService;

    @InjectMocks
    private ContactService service;

    private final Company company = new Company(OWNER, "ACME GmbH", null, null);

    @Test
    void create_stripsNameAndLinksCompany() {
        when(companyService.getEntity(OWNER, 1L)).thenReturn(company);
        when(repository.save(any(Contact.class))).thenAnswer(call -> call.getArgument(0));

        var response = service.create(OWNER, 1L,
                new ContactRequest("  Erika Muster ", "Recruiterin", "erika@example.com", null, null, null));

        assertThat(response.name()).isEqualTo("Erika Muster");
        assertThat(response.role()).isEqualTo("Recruiterin");
    }

    @Test
    void create_foreignCompany_throwsNotFoundAndSavesNothing() {
        when(companyService.getEntity(OWNER, 99L)).thenThrow(new ResourceNotFoundException("Firma", 99L));

        assertThatThrownBy(() -> service.create(OWNER, 99L,
                new ContactRequest("Erika", null, null, null, null, null)))
                .isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(repository);
    }

    @Test
    void update_staleVersion_throwsConflict() {
        Contact contact = new Contact(company, "Erika", null, null, null, null);
        ReflectionTestUtils.setField(contact, "version", 3L);
        when(companyService.getEntity(OWNER, 1L)).thenReturn(company);
        when(repository.findByIdAndCompanyId(5L, 1L)).thenReturn(Optional.of(contact));

        assertThatThrownBy(() -> service.update(OWNER, 1L, 5L,
                new ContactRequest("Erika", null, null, null, null, 2L)))
                .isInstanceOf(VersionConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void delete_contactOfOtherCompany_throwsNotFound() {
        when(companyService.getEntity(OWNER, 1L)).thenReturn(company);
        when(repository.findByIdAndCompanyId(5L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(OWNER, 1L, 5L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Kontakt mit ID 5 wurde nicht gefunden");
        verify(repository, never()).delete(any(Contact.class));
    }
}
