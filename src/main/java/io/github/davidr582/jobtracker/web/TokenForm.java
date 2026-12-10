package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.token.ApiTokenScope;
import java.util.EnumSet;
import java.util.Set;

/**
 * Formular "Neues API-Token". Die Prüfung (Name, Scopes, Laufzeit) macht der
 * ApiTokenService selbst, weil es dort ohnehin geprüft werden muss.
 *
 * <p>Spring wandelt die angehakten Checkboxen ({@code scopes=SUGGESTIONS_WRITE})
 * automatisch in Enum-Werte um.
 */
public class TokenForm {

    private String name;
    /** Vorbelegt mit dem Scope für den Mail-Agenten: der häufigste Fall. */
    private Set<ApiTokenScope> scopes = EnumSet.of(ApiTokenScope.SUGGESTIONS_WRITE);
    private int validDays = 90;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Set<ApiTokenScope> getScopes() {
        return scopes;
    }

    public void setScopes(Set<ApiTokenScope> scopes) {
        this.scopes = scopes;
    }

    public int getValidDays() {
        return validDays;
    }

    public void setValidDays(int validDays) {
        this.validDays = validDays;
    }
}
