package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.activity.ActivityService;
import io.github.davidr582.jobtracker.activity.ActivityType;
import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.followup.FollowUpService;
import io.github.davidr582.jobtracker.interview.InterviewService;
import io.github.davidr582.jobtracker.interview.InterviewType;
import io.github.davidr582.jobtracker.security.AppUser;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Seiten einer Bewerbung: anlegen, ansehen, bearbeiten, löschen, dazu Interviews
 * und Aktivitäten.
 *
 * <p>Alle Zugriffe laufen über dieselben Services wie die API, mit der ID des
 * angemeldeten Nutzers. Fremde Bewerbungen ergeben darum auch hier "nicht gefunden".
 *
 * <p>Nur GET und POST: HTML-Formulare kennen kein PUT oder DELETE. Löschen ist darum
 * {@code POST .../delete}. (Ein Link zum Löschen wäre gefährlich: Links ruft der
 * Browser auch beim Vorladen oder über ein {@code <img>} auf einer fremden Seite auf.)
 */
@Controller
@RequestMapping("/applications")
public class ApplicationPageController {

    private final JobApplicationService applications;
    private final CompanyService companies;
    private final InterviewService interviews;
    private final RecordValidation validation;
    private final UiFormat uiFormat;
    private final FollowUpService followUps;
    private final ActivityService activities;
    private final Clock clock;

    public ApplicationPageController(JobApplicationService applications, CompanyService companies,
                                     InterviewService interviews, RecordValidation validation, UiFormat uiFormat,
                                     FollowUpService followUps, ActivityService activities, Clock clock) {
        this.applications = applications;
        this.companies = companies;
        this.interviews = interviews;
        this.validation = validation;
        this.uiFormat = uiFormat;
        this.followUps = followUps;
        this.activities = activities;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ Ansehen

    @GetMapping("/{id}")
    String detail(@AuthenticationPrincipal AppUser user, @PathVariable Long id, Model model) {
        return detailPage(user, id, model);
    }

    @PostMapping("/{id}/status")
    String changeStatus(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                        @RequestParam ApplicationStatus status, @RequestParam(required = false) Long version,
                        RedirectAttributes redirect) {
        try {
            applications.changeStatus(user.id(), id, status, version);
        } catch (ConflictException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/applications/" + id;
    }

    @PostMapping("/{id}/status/undo")
    String undoStatus(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                      @RequestParam(required = false) Long version, RedirectAttributes redirect) {
        try {
            applications.undoLastStatusChange(user.id(), id, version);
        } catch (ConflictException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/applications/" + id;
    }

    // ------------------------------------------------------------------ Anlegen

    @GetMapping("/new")
    String newForm(@AuthenticationPrincipal AppUser user, Model model) {
        return showForm(user, model, new ApplicationForm(), null);
    }

    @PostMapping
    String create(@AuthenticationPrincipal AppUser user, @ModelAttribute("form") ApplicationForm form,
                  BindingResult result, Model model) {
        validation.validate(form.toCreateRequest(), result, ignoredWhenNewCompany(form));
        createCompanyIfRequested(user, form, result);
        if (result.hasErrors()) {
            return showForm(user, model, form, null);
        }
        ApplicationResponse created = applications.create(user.id(), form.toCreateRequest());
        return "redirect:/applications/" + created.id();
    }

    // ------------------------------------------------------------------ Bearbeiten

    @GetMapping("/{id}/edit")
    String editForm(@AuthenticationPrincipal AppUser user, @PathVariable Long id, Model model) {
        return showForm(user, model, ApplicationForm.from(applications.findById(user.id(), id)), id);
    }

    @PostMapping("/{id}")
    String update(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                  @ModelAttribute("form") ApplicationForm form, BindingResult result, Model model) {
        validation.validate(form.toUpdateRequest(), result, ignoredWhenNewCompany(form));
        createCompanyIfRequested(user, form, result);
        if (!result.hasErrors()) {
            try {
                applications.update(user.id(), id, form.toUpdateRequest());
                return "redirect:/applications/" + id;
            } catch (ConflictException e) {
                // z. B. in einem anderen Tab inzwischen geändert (Optimistic Locking)
                result.reject("conflict", e.getMessage());
            }
        }
        return showForm(user, model, form, id);
    }

    @PostMapping("/{id}/delete")
    String delete(@AuthenticationPrincipal AppUser user, @PathVariable Long id) {
        applications.delete(user.id(), id);
        return "redirect:/board";
    }

    // ------------------------------------------------------------------ Interviews

    /**
     * Neues Interview. Mit htmx kommt nur der Abschnitt "Interviews" zurück und ersetzt
     * den alten; ohne JavaScript leiten wir auf die Detailseite weiter.
     */
    @PostMapping("/{id}/interviews")
    String addInterview(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                        @ModelAttribute("interviewForm") InterviewForm form, BindingResult result,
                        @RequestHeader(value = "HX-Request", required = false) String htmxRequest, Model model) {
        validation.validate(form.toRequest(uiFormat.zone()), result);
        if (!result.hasErrors()) {
            interviews.create(user.id(), id, form.toRequest(uiFormat.zone()));
            if (htmxRequest == null) {
                return "redirect:/applications/" + id;
            }
            form = new InterviewForm();   // nach Erfolg ein leeres Formular zeigen
        } else if (htmxRequest == null) {
            return detailPage(user, id, model);   // fehlerhaftes Formular steht schon im Model
        }
        model.addAttribute("app", applications.findById(user.id(), id));
        addInterviews(user, id, model, form);
        return "applications/detail :: interviews";
    }

    @PostMapping("/{id}/interviews/{interviewId}/delete")
    String deleteInterview(@AuthenticationPrincipal AppUser user, @PathVariable Long id, @PathVariable Long interviewId,
                           @RequestHeader(value = "HX-Request", required = false) String htmxRequest, Model model) {
        interviews.delete(user.id(), id, interviewId);
        if (htmxRequest == null) {
            return "redirect:/applications/" + id;
        }
        model.addAttribute("app", applications.findById(user.id(), id));
        addInterviews(user, id, model, new InterviewForm());
        return "applications/detail :: interviews";
    }

    // ------------------------------------------------------------------ Aktivitäten

    /**
     * Neue Aktivität, aufgebaut wie {@link #addInterview}. Mit htmx kommt der Abschnitt
     * "Aktivitäten" zurück, dazu "out of band" der Hinweis "Nachfassen?" oben auf der
     * Seite: Nach einem Anruf soll er sofort verschwinden.
     */
    @PostMapping("/{id}/activities")
    String addActivity(@AuthenticationPrincipal AppUser user, @PathVariable Long id,
                       @ModelAttribute("activityForm") ActivityForm form, BindingResult result,
                       @RequestHeader(value = "HX-Request", required = false) String htmxRequest, Model model) {
        validation.validate(form.toRequest(), result);
        if (!result.hasErrors()) {
            activities.create(user.id(), id, form.toRequest());
            if (htmxRequest == null) {
                return "redirect:/applications/" + id;
            }
            form = new ActivityForm(today());   // nach Erfolg ein leeres Formular zeigen
        } else if (htmxRequest == null) {
            return detailPage(user, id, model);
        }
        return activitySection(user, id, model, form);
    }

    @PostMapping("/{id}/activities/{activityId}/delete")
    String deleteActivity(@AuthenticationPrincipal AppUser user, @PathVariable Long id, @PathVariable Long activityId,
                          @RequestHeader(value = "HX-Request", required = false) String htmxRequest, Model model) {
        activities.delete(user.id(), id, activityId);
        if (htmxRequest == null) {
            return "redirect:/applications/" + id;
        }
        return activitySection(user, id, model, new ActivityForm(today()));
    }

    // ------------------------------------------------------------------ Hilfsmethoden

    /**
     * Die komplette Detailseite. Ein Formular, das schon im Model steht (weil es Fehler
     * hat), bleibt erhalten; sonst kommt ein leeres hinein.
     */
    private String detailPage(AppUser user, Long id, Model model) {
        model.addAttribute("app", applications.findById(user.id(), id));
        model.addAttribute("history", applications.history(user.id(), id));
        model.addAttribute("quietDays", followUps.overdue(user.id()).get(id));
        addInterviews(user, id, model, model.containsAttribute("interviewForm")
                ? (InterviewForm) model.getAttribute("interviewForm") : new InterviewForm());
        addActivities(user, id, model, model.containsAttribute("activityForm")
                ? (ActivityForm) model.getAttribute("activityForm") : new ActivityForm(today()));
        return "applications/detail";
    }

    /** Nur der Abschnitt "Aktivitäten" plus der Hinweis "Nachfassen?" zum Austauschen per htmx. */
    private String activitySection(AppUser user, Long id, Model model, ActivityForm form) {
        model.addAttribute("app", applications.findById(user.id(), id));
        model.addAttribute("quietDays", followUps.overdue(user.id()).get(id));
        model.addAttribute("followUpOutOfBand", true);
        addActivities(user, id, model, form);
        return "applications/detail :: activities";
    }

    private void addActivities(AppUser user, Long applicationId, Model model, ActivityForm form) {
        model.addAttribute("activities", activities.findAll(user.id(), applicationId));
        model.addAttribute("activityForm", form);
        model.addAttribute("activityTypes", ActivityType.values());
    }

    /** Heute aus Sicht der Oberfläche (deutsche Zeit), nicht der Server-Zeitzone. */
    private LocalDate today() {
        return LocalDate.now(clock.withZone(uiFormat.zone()));
    }

    private String showForm(AppUser user, Model model, ApplicationForm form, Long id) {
        model.addAttribute("form", form);
        model.addAttribute("applicationId", id);
        model.addAttribute("companies", companies.findAll(user.id()));
        model.addAttribute("statuses", ApplicationStatus.values());
        model.addAttribute("sources", ApplicationSource.values());
        return "applications/form";
    }

    private void addInterviews(AppUser user, Long applicationId, Model model, InterviewForm form) {
        model.addAttribute("interviews", interviews.findAll(user.id(), applicationId));
        model.addAttribute("interviewForm", form);
        model.addAttribute("interviewTypes", InterviewType.values());
    }

    private static boolean wantsNewCompany(ApplicationForm form) {
        return form.getCompanyId() == null && form.getNewCompanyName() != null && !form.getNewCompanyName().isBlank();
    }

    /** Bei einer neuen Firma ist "keine Firma ausgewählt" kein Fehler. */
    private static String[] ignoredWhenNewCompany(ApplicationForm form) {
        return wantsNewCompany(form) ? new String[] {"companyId"} : new String[0];
    }

    /**
     * Wer keine Firma ausgewählt, aber einen neuen Namen eingegeben hat, bekommt die
     * Firma mit angelegt. Erst NACH der Prüfung der übrigen Felder, sonst entstünde bei
     * einem fehlerhaften Formular eine Firma, obwohl die Bewerbung abgelehnt wird.
     */
    private void createCompanyIfRequested(AppUser user, ApplicationForm form, BindingResult result) {
        if (!wantsNewCompany(form) || result.hasErrors()) {
            return;
        }
        String name = form.getNewCompanyName();
        try {
            form.setCompanyId(companies.create(user.id(), new CompanyRequest(name.strip(), null, null, null)).id());
            form.setNewCompanyName(null);
        } catch (ConflictException e) {
            result.rejectValue("newCompanyName", "duplicate", e.getMessage());
        }
    }
}
