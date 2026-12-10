package io.github.davidr582.jobtracker.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.common.VersionConflictException;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class CompanyServiceTest {

    /** Der angemeldete Nutzer in allen Tests. */
    private static final long OWNER = 7L;

    @Mock
    private CompanyRepository repository;

    /** @InjectMocks: Mockito baut den Service selbst und übergibt die @Mock-Felder. */
    @InjectMocks
    private CompanyService service;

    private static Company company(String name) {
        return new Company(OWNER, name, null, null);
    }

    @Test
    void create_stripsNameAndSavesForOwner() {
        when(repository.existsByOwnerIdAndNameIgnoreCase(OWNER, "ACME GmbH")).thenReturn(false);
        when(repository.save(any(Company.class))).thenAnswer(call -> call.getArgument(0));

        service.create(OWNER, new CompanyRequest("  ACME GmbH  ", null, "Berlin", null));

        ArgumentCaptor<Company> saved = ArgumentCaptor.forClass(Company.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("ACME GmbH");
        assertThat(saved.getValue().getLocation()).isEqualTo("Berlin");
        assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER);
    }

    @Test
    void create_duplicateName_throwsConflictAndSavesNothing() {
        when(repository.existsByOwnerIdAndNameIgnoreCase(OWNER, "ACME GmbH")).thenReturn(true);

        assertThatThrownBy(() -> service.create(OWNER, new CompanyRequest("ACME GmbH", null, null, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("existiert bereits");
        verify(repository, never()).save(any());
    }

    @Test
    void update_ownNameWithNewDetails_savesChanges() {
        Company company = new Company(OWNER, "ACME GmbH", "https://alt.example", "Berlin");
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(company));
        when(repository.existsByOwnerIdAndNameIgnoreCaseAndIdNot(OWNER, "ACME GmbH", 1L)).thenReturn(false);
        when(repository.saveAndFlush(company)).thenReturn(company);

        var response = service.update(OWNER, 1L, new CompanyRequest(" ACME GmbH ", null, "Hamburg", null));

        assertThat(response.name()).isEqualTo("ACME GmbH");
        assertThat(response.website()).isNull();
        assertThat(response.location()).isEqualTo("Hamburg");
    }

    @Test
    void update_nameOfAnotherCompany_throwsConflict() {
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(company("Alt")));
        when(repository.existsByOwnerIdAndNameIgnoreCaseAndIdNot(OWNER, "Andere AG", 1L)).thenReturn(true);

        assertThatThrownBy(() -> service.update(OWNER, 1L, new CompanyRequest("Andere AG", null, null, null)))
                .isInstanceOf(ConflictException.class);
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void update_withOutdatedVersion_throwsVersionConflictAndSavesNothing() {
        Company company = company("ACME GmbH");
        ReflectionTestUtils.setField(company, "version", 4L); // sonst setzt das Hibernate
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(company));

        assertThatThrownBy(() -> service.update(OWNER, 1L, new CompanyRequest("Neu", null, null, 3L)))
                .isInstanceOfSatisfying(VersionConflictException.class, ex -> assertThat(ex.details())
                        .containsEntry("sentVersion", 3L)
                        .containsEntry("currentVersion", 4L));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void delete_companyWithApplications_throwsConflictAndDeletesNothing() {
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(company("ACME GmbH")));
        when(repository.hasApplications(1L)).thenReturn(true);

        assertThatThrownBy(() -> service.delete(OWNER, 1L))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Firma 'ACME GmbH' hat noch Bewerbungen und kann nicht gelöscht werden");
        verify(repository, never()).delete(any());
    }

    @Test
    void delete_companyWithoutApplications_deletesIt() {
        Company company = company("ACME GmbH");
        when(repository.findByIdAndOwnerId(1L, OWNER)).thenReturn(Optional.of(company));
        when(repository.hasApplications(1L)).thenReturn(false);

        service.delete(OWNER, 1L);

        verify(repository).delete(company);
    }

    @Test
    void getEntity_unknownOrForeignId_throwsNotFound() {
        // Das Repository findet nichts, egal ob es die ID gar nicht gibt oder sie
        // einem anderen Nutzer gehört. Der Service kann (und soll) das nicht unterscheiden.
        when(repository.findByIdAndOwnerId(9L, OWNER)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getEntity(OWNER, 9L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Firma mit ID 9 wurde nicht gefunden");
    }
}
