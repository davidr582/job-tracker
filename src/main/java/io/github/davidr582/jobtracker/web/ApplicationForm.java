package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.application.dto.UpdateApplicationRequest;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Formular zum Anlegen und Bearbeiten einer Bewerbung.
 *
 * <p>Die Felder heißen wie in {@link CreateApplicationRequest}, damit
 * {@link RecordValidation} Fehler dem richtigen Feld zuordnen kann. Zwei Unterschiede
 * zur API: Tags sind hier ein Text ("java, remote"), und statt einer Firma kann man
 * auch den Namen einer neuen eingeben.
 */
public class ApplicationForm {

    private String position;
    private Long companyId;
    private String newCompanyName;
    private ApplicationStatus status = ApplicationStatus.WISHLIST;
    private ApplicationSource source;
    private String jobUrl;
    private LocalDate appliedOn;
    private String notes;
    private String tags;
    private Long version;

    public static ApplicationForm from(ApplicationResponse app) {
        ApplicationForm form = new ApplicationForm();
        form.position = app.position();
        form.companyId = app.company().id();
        form.status = app.status();
        form.source = app.source();
        form.jobUrl = app.jobUrl();
        form.appliedOn = app.appliedOn();
        form.notes = app.notes();
        form.tags = String.join(", ", app.tags());
        form.version = app.version();
        return form;
    }

    public CreateApplicationRequest toCreateRequest() {
        return new CreateApplicationRequest(position, companyId, status, source, blankToNull(jobUrl),
                appliedOn, blankToNull(notes), tagSet());
    }

    public UpdateApplicationRequest toUpdateRequest() {
        return new UpdateApplicationRequest(position, companyId, source, blankToNull(jobUrl),
                appliedOn, blankToNull(notes), tagSet(), version);
    }

    /** "Java, remote,  ,java" -> [Java, remote, java]; doppelte fasst der Service zusammen. */
    Set<String> tagSet() {
        if (tags == null || tags.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(tags.split(","))
                .map(String::strip)
                .filter(tag -> !tag.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Ein leeres Textfeld kommt als "" an, gemeint ist aber "nichts". */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    // --- Getter und Setter: Spring füllt das Formular darüber ---

    public String getPosition() { return position; }
    public void setPosition(String position) { this.position = position; }
    public Long getCompanyId() { return companyId; }
    public void setCompanyId(Long companyId) { this.companyId = companyId; }
    public String getNewCompanyName() { return newCompanyName; }
    public void setNewCompanyName(String newCompanyName) { this.newCompanyName = newCompanyName; }
    public ApplicationStatus getStatus() { return status; }
    public void setStatus(ApplicationStatus status) { this.status = status; }
    public ApplicationSource getSource() { return source; }
    public void setSource(ApplicationSource source) { this.source = source; }
    public String getJobUrl() { return jobUrl; }
    public void setJobUrl(String jobUrl) { this.jobUrl = jobUrl; }
    public LocalDate getAppliedOn() { return appliedOn; }
    public void setAppliedOn(LocalDate appliedOn) { this.appliedOn = appliedOn; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
