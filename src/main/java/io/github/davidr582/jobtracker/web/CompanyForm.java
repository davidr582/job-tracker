package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.company.dto.CompanyResponse;

/**
 * Formular zum Anlegen und Bearbeiten einer Firma.
 *
 * <p>Die Prüfregeln stehen NICHT hier, sondern an {@link CompanyRequest} (dasselbe
 * Objekt, das auch die API prüft). {@link RecordValidation} überträgt die Fehler aufs
 * Formular, so gelten im Browser und in der API immer dieselben Regeln.
 */
public class CompanyForm {

    private String name;
    private String website;
    private String location;
    private Long version;

    public static CompanyForm from(CompanyResponse company) {
        CompanyForm form = new CompanyForm();
        form.name = company.name();
        form.website = company.website();
        form.location = company.location();
        form.version = company.version();
        return form;
    }

    public CompanyRequest toRequest() {
        return new CompanyRequest(name, FormText.blankToNull(website), FormText.blankToNull(location), version);
    }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getWebsite() { return website; }
    public void setWebsite(String website) { this.website = website; }
    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
