package io.github.davidr582.jobtracker.company;

import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.company.dto.CompanyResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Jede Methode bekommt die ID des angemeldeten Nutzers ({@code ownerId}) und arbeitet
 * nur mit dessen Firmen.
 *
 * <p><b>Warum 404 und nicht 403 bei fremden Firmen?</b> 403 ("verboten") würde
 * verraten, dass es die Firma mit dieser ID gibt. Ein Angreifer könnte so alle IDs
 * durchprobieren und zählen, wie viele Firmen existieren. Mit 404 sieht eine fremde
 * Firma genauso aus wie eine, die es nie gab.
 */
@Service
@Transactional(readOnly = true)
public class CompanyService {

    private static final String RESOURCE_NAME = "Firma";

    private final CompanyRepository repository;

    public CompanyService(CompanyRepository repository) {
        this.repository = repository;
    }

    public List<CompanyResponse> findAll(Long ownerId) {
        return repository.findAllByOwnerIdOrderByNameAsc(ownerId).stream()
                .map(CompanyResponse::from)
                .toList();
    }

    public CompanyResponse findById(Long ownerId, Long id) {
        return CompanyResponse.from(getEntity(ownerId, id));
    }

    @Transactional
    public CompanyResponse create(Long ownerId, CompanyRequest request) {
        String name = request.name().strip();
        if (repository.existsByOwnerIdAndNameIgnoreCase(ownerId, name)) {
            throw new ConflictException("Eine Firma mit dem Namen '%s' existiert bereits".formatted(name));
        }
        Company saved = repository.save(new Company(ownerId, name, request.website(), request.location()));
        return CompanyResponse.from(saved);
    }

    /**
     * Die Firma mit diesem Namen (Groß-/Kleinschreibung egal), oder eine neue. Für
     * Vorschläge aus Mails: Dort kennen wir nur den Namen, keine ID.
     */
    @Transactional
    public Company findOrCreate(Long ownerId, String name) {
        String clean = name.strip();
        return repository.findByOwnerIdAndNameIgnoreCase(ownerId, clean)
                .orElseGet(() -> repository.save(new Company(ownerId, clean, null, null)));
    }

    @Transactional
    public CompanyResponse update(Long ownerId, Long id, CompanyRequest request) {
        Company company = getEntity(ownerId, id);
        company.verifyVersion(request.version());
        String name = request.name().strip();
        if (repository.existsByOwnerIdAndNameIgnoreCaseAndIdNot(ownerId, name, id)) {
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
    public void delete(Long ownerId, Long id) {
        Company company = getEntity(ownerId, id);
        if (repository.hasApplications(id)) {
            throw new ConflictException(
                    "Firma '%s' hat noch Bewerbungen und kann nicht gelöscht werden".formatted(company.getName()));
        }
        repository.delete(company);
    }

    /**
     * Für andere Services (z. B. Bewerbungen), die eine Firma als Entity brauchen.
     * Wirft 404, wenn es die Firma nicht gibt ODER sie einem anderen Nutzer gehört.
     */
    public Company getEntity(Long ownerId, Long id) {
        return repository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
    }
}
