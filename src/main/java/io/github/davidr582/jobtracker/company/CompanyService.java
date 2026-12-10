package io.github.davidr582.jobtracker.company;

import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.company.dto.CompanyResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CompanyService {

    private static final String RESOURCE_NAME = "Firma";

    private final CompanyRepository repository;

    public CompanyService(CompanyRepository repository) {
        this.repository = repository;
    }

    public List<CompanyResponse> findAll() {
        return repository.findAllByOrderByNameAsc().stream()
                .map(CompanyResponse::from)
                .toList();
    }

    public CompanyResponse findById(Long id) {
        return CompanyResponse.from(getEntity(id));
    }

    @Transactional
    public CompanyResponse create(CompanyRequest request) {
        String name = request.name().strip();
        if (repository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Eine Firma mit dem Namen '%s' existiert bereits".formatted(name));
        }
        Company saved = repository.save(new Company(name, request.website(), request.location()));
        return CompanyResponse.from(saved);
    }

    @Transactional
    public CompanyResponse update(Long id, CompanyRequest request) {
        Company company = getEntity(id);
        String name = request.name().strip();
        if (repository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("Eine Firma mit dem Namen '%s' existiert bereits".formatted(name));
        }
        company.setName(name);
        company.setWebsite(request.website());
        company.setLocation(request.location());
        // saveAndFlush statt Dirty Checking am Transaktionsende: So ist updatedAt
        // schon gesetzt, wenn wir unten die Antwort bauen.
        return CompanyResponse.from(repository.saveAndFlush(company));
    }

    /**
     * Eine Firma mit Bewerbungen darf nicht gelöscht werden, sonst würden die
     * Bewerbungen ins Leere zeigen. Die Datenbank würde das per Fremdschlüssel
     * ohnehin verhindern, aber mit einer unverständlichen Fehlermeldung.
     */
    @Transactional
    public void delete(Long id) {
        Company company = getEntity(id);
        if (repository.hasApplications(id)) {
            throw new ConflictException(
                    "Firma '%s' hat noch Bewerbungen und kann nicht gelöscht werden".formatted(company.getName()));
        }
        repository.delete(company);
    }

    /**
     * Für andere Services (z. B. Bewerbungen), die eine Firma als Entity brauchen.
     */
    public Company getEntity(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
    }
}
