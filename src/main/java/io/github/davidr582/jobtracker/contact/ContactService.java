package io.github.davidr582.jobtracker.contact;

import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.contact.dto.ContactRequest;
import io.github.davidr582.jobtracker.contact.dto.ContactResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Kontakte einer Firma. Zuerst wird immer die Firma nutzerbezogen geladen
 * (fremd → 404), erst dann der Kontakt innerhalb dieser Firma.
 */
@Service
@Transactional(readOnly = true)
public class ContactService {

    private static final String RESOURCE_NAME = "Kontakt";

    private final ContactRepository repository;
    private final CompanyService companyService;

    public ContactService(ContactRepository repository, CompanyService companyService) {
        this.repository = repository;
        this.companyService = companyService;
    }

    public List<ContactResponse> findAll(Long ownerId, Long companyId) {
        companyService.getEntity(ownerId, companyId);
        return repository.findAllByCompanyIdOrderByNameAsc(companyId).stream()
                .map(ContactResponse::from)
                .toList();
    }

    public ContactResponse findById(Long ownerId, Long companyId, Long id) {
        return ContactResponse.from(getOrThrow(ownerId, companyId, id));
    }

    @Transactional
    public ContactResponse create(Long ownerId, Long companyId, ContactRequest request) {
        Company company = companyService.getEntity(ownerId, companyId);
        Contact contact = new Contact(company, request.name().strip(), request.role(), request.email(),
                request.phone(), request.notes());
        return ContactResponse.from(repository.save(contact));
    }

    @Transactional
    public ContactResponse update(Long ownerId, Long companyId, Long id, ContactRequest request) {
        Contact contact = getOrThrow(ownerId, companyId, id);
        contact.verifyVersion(request.version());
        contact.update(request.name().strip(), request.role(), request.email(), request.phone(), request.notes());
        return ContactResponse.from(repository.saveAndFlush(contact));
    }

    @Transactional
    public void delete(Long ownerId, Long companyId, Long id) {
        repository.delete(getOrThrow(ownerId, companyId, id));
    }

    private Contact getOrThrow(Long ownerId, Long companyId, Long id) {
        companyService.getEntity(ownerId, companyId);
        return repository.findByIdAndCompanyId(id, companyId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
    }
}
