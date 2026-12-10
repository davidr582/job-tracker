package io.github.davidr582.jobtracker.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CompanyServiceTest {

    @Mock
    private CompanyRepository repository;

    /** @InjectMocks: Mockito baut den Service selbst und übergibt die @Mock-Felder. */
    @InjectMocks
    private CompanyService service;

    @Test
    void create_stripsNameAndSaves() {
        when(repository.existsByNameIgnoreCase("ACME GmbH")).thenReturn(false);
        when(repository.save(any(Company.class))).thenAnswer(call -> call.getArgument(0));

        service.create(new CompanyRequest("  ACME GmbH  ", null, "Berlin"));

        ArgumentCaptor<Company> saved = ArgumentCaptor.forClass(Company.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("ACME GmbH");
        assertThat(saved.getValue().getLocation()).isEqualTo("Berlin");
    }

    @Test
    void create_duplicateName_throwsConflictAndSavesNothing() {
        when(repository.existsByNameIgnoreCase("ACME GmbH")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CompanyRequest("ACME GmbH", null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("existiert bereits");
        verify(repository, never()).save(any());
    }

    @Test
    void update_ownNameWithNewDetails_savesChanges() {
        Company company = new Company("ACME GmbH", "https://alt.example", "Berlin");
        when(repository.findById(1L)).thenReturn(Optional.of(company));
        when(repository.existsByNameIgnoreCaseAndIdNot("ACME GmbH", 1L)).thenReturn(false);
        when(repository.saveAndFlush(company)).thenReturn(company);

        var response = service.update(1L, new CompanyRequest(" ACME GmbH ", null, "Hamburg"));

        assertThat(response.name()).isEqualTo("ACME GmbH");
        assertThat(response.website()).isNull();
        assertThat(response.location()).isEqualTo("Hamburg");
    }

    @Test
    void update_nameOfAnotherCompany_throwsConflict() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Company("Alt", null, null)));
        when(repository.existsByNameIgnoreCaseAndIdNot("Andere AG", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(1L, new CompanyRequest("Andere AG", null, null)))
                .isInstanceOf(ConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void delete_companyWithApplications_throwsConflictAndDeletesNothing() {
        when(repository.findById(1L)).thenReturn(Optional.of(new Company("ACME GmbH", null, null)));
        when(repository.hasApplications(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Firma 'ACME GmbH' hat noch Bewerbungen und kann nicht gelöscht werden");
        verify(repository, never()).delete(any());
    }

    @Test
    void delete_companyWithoutApplications_deletesIt() {
        Company company = new Company("ACME GmbH", null, null);
        when(repository.findById(1L)).thenReturn(Optional.of(company));
        when(repository.hasApplications(1L)).thenReturn(false);

        service.delete(1L);

        verify(repository).delete(company);
    }

    @Test
    void getEntity_unknownId_throwsNotFound() {
        when(repository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getEntity(9L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Firma mit ID 9 wurde nicht gefunden");
    }
}
