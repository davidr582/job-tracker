package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.activity.ActivityType;
import io.github.davidr582.jobtracker.activity.dto.ActivityRequest;
import java.time.LocalDate;

/**
 * Formular "Aktivität eintragen" auf der Detailseite. Vorbelegt mit heute und "Anruf",
 * dem häufigsten Fall.
 */
public class ActivityForm {

    private LocalDate occurredOn;
    private ActivityType type = ActivityType.CALL;
    private String text;

    /** Für Spring: Beim Absenden füllt es die Felder über die Setter. */
    public ActivityForm() {
    }

    public ActivityForm(LocalDate today) {
        this.occurredOn = today;
    }

    public ActivityRequest toRequest() {
        return new ActivityRequest(occurredOn, type, FormText.blankToNull(text));
    }

    public LocalDate getOccurredOn() { return occurredOn; }
    public void setOccurredOn(LocalDate occurredOn) { this.occurredOn = occurredOn; }
    public ActivityType getType() { return type; }
    public void setType(ActivityType type) { this.type = type; }
    public String getText() { return text; }
    public void setText(String text) { this.text = text; }
}
