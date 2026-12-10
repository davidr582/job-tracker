package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.contact.dto.ContactRequest;

/** Formular für einen neuen Ansprechpartner einer Firma. Prüfregeln: siehe {@link ContactRequest}. */
public class ContactForm {

    private String name;
    private String role;
    private String email;
    private String phone;
    private String notes;

    public ContactRequest toRequest() {
        return new ContactRequest(name, FormText.blankToNull(role), FormText.blankToNull(email),
                FormText.blankToNull(phone), FormText.blankToNull(notes), null);
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
