package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.VersionConflictException;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyResponse;
import io.github.davidr582.jobtracker.contact.ContactService;
import io.github.davidr582.jobtracker.security.AppUser;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Seiten für Firmen und ihre Ansprechpartner.
 *
 * <p>Aufbau wie bei den Bewerbungen: dieselben Services wie die API, fremde Firmen
 * ergeben 404, Löschen nur per POST.
 */
@Controller
@RequestMapping("/companies")
public class CompanyPageController {

    private final CompanyService companies;
    private final ContactService contacts;
    private final JobApplicationService applications;
    private final RecordValidation validation;

    public CompanyPageController(CompanyService companies, ContactService contacts,
                                 JobApplicationService applications, RecordValidation validation) {
        this.companies = companies;
        this.contacts = contacts;
        this.applications = applications;
        this.validation = validation;
    }

    @GetMapping
    String list(@AuthenticationPrincipal AppUser user, Model model) {
        model.addAttribute("companies", companies.findAll(user.id()));
        return "companies/list";
    }

    @GetMapping("/{id}")
    String detail(@AuthenticationPrincipal AppUser user, @PathVariable Long id, Model model) {
        return showDetail(user, id, model, new ContactForm());
    }

    // ------------------------------------------------------------------ Anlegen / Bearbeiten

    @GetMapping("/new")
    String newForm(Model model) {
        return showForm(model, new CompanyForm(), null);
    }

    @PostMapping
    String create(@AuthenticationPrincipal AppUser user, @ModelAttribute("form") CompanyForm form,
                  BindingResult result, Model model) {
        validation.validate(form.toRequest(), result);
        if (!result.hasErrors()) {
            try {
                CompanyResponse created = companies.create(user.id(), form.toRequest());
                return "redirect:/companies/" + created.id();
            } catch (ConflictException e) {
                result.rejectValue("name", "duplicate", e.getMessage());   // Name schon vergeben
            }
        }
        return showForm(model, form, null);
    }

    @GetMapping("/{id}/edit")
    String editForm(@AuthenticationPrincipal AppUser user, @PathVariable Long id, Model model) {
        return showForm(model, CompanyForm.from(companies.findById(user.id(), id)), id);
    }

    @PostMapping("/{id}")
    String update(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                  @ModelAttribute("form") CompanyForm form, BindingResult result, Model model) {
        validation.validate(form.toRequest(), result);
        if (!result.hasErrors()) {
            try {
                companies.update(user.id(), id, form.toRequest());
                return "redirect:/companies/" + id;
            } catch (VersionConflictException e) {
                result.reject("conflict", e.getMessage());   // betrifft das ganze Formular
            } catch (ConflictException e) {
                result.rejectValue("name", "duplicate", e.getMessage());
            }
        }
        return showForm(model, form, id);
    }

    /** Firmen mit Bewerbungen lehnt der Service ab; die Meldung erscheint auf der Detailseite. */
    @PostMapping("/{id}/delete")
    String delete(@AuthenticationPrincipal AppUser user, @PathVariable Long id, RedirectAttributes redirect) {
        try {
            companies.delete(user.id(), id);
            return "redirect:/companies";
        } catch (ConflictException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/companies/" + id;
        }
    }

    // ------------------------------------------------------------------ Kontakte

    @PostMapping("/{id}/contacts")
    String addContact(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                      @ModelAttribute("contactForm") ContactForm form, BindingResult result, Model model) {
        validation.validate(form.toRequest(), result);
        if (result.hasErrors()) {
            return showDetail(user, id, model, form);
        }
        contacts.create(user.id(), id, form.toRequest());
        return "redirect:/companies/" + id + "#contacts";
    }

    @PostMapping("/{id}/contacts/{contactId}/delete")
    String deleteContact(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                         @PathVariable Long contactId) {
        contacts.delete(user.id(), id, contactId);
        return "redirect:/companies/" + id + "#contacts";
    }

    // ------------------------------------------------------------------ Hilfsmethoden

    private String showDetail(AppUser user, Long id, Model model, ContactForm contactForm) {
        model.addAttribute("company", companies.findById(user.id(), id));
        model.addAttribute("contacts", contacts.findAll(user.id(), id));
        model.addAttribute("applications", applications.findByCompany(user.id(), id,
                Pageable.unpaged(Sort.by(Sort.Direction.DESC, "updatedAt"))).getContent());
        model.addAttribute("contactForm", contactForm);
        return "companies/detail";
    }

    private static String showForm(Model model, CompanyForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("companyId", id);
        return "companies/form";
    }
}
