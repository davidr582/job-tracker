package io.github.davidr582.jobtracker.token;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Was ein API-Token darf ("Scope" = Geltungsbereich).
 *
 * <p>Ein Token für einen Mail-Agenten soll Vorschläge einreichen, aber keine
 * Bewerbungen löschen können. Darum bekommt jedes Token nur die Scopes, die es
 * wirklich braucht ("Prinzip der geringsten Rechte"). Gerät es in falsche Hände, ist
 * der Schaden begrenzt.
 *
 * <p>Spring Security kennt Scopes als "Authorities" mit dem Präfix {@code SCOPE_},
 * z. B. {@code SCOPE_suggestions:write}. Darauf prüfen die Regeln in der SecurityConfig.
 */
public enum ApiTokenScope {

    SUGGESTIONS_WRITE("suggestions:write", "Vorschläge aus Mails einreichen"),
    APPLICATIONS_READ("applications:read", "Bewerbungen und Firmen lesen");

    private final String value;
    private final String description;

    ApiTokenScope(String value, String description) {
        this.value = value;
        this.description = description;
    }

    public String value() {
        return value;
    }

    public String description() {
        return description;
    }

    /** Die Authority für Spring Security, z. B. "SCOPE_suggestions:write". */
    public String authority() {
        return "SCOPE_" + value;
    }

    /** Für die Datenbankspalte: "suggestions:write applications:read". */
    static String join(Set<ApiTokenScope> scopes) {
        return scopes.stream().map(ApiTokenScope::value).sorted().collect(Collectors.joining(" "));
    }

    /** Gegenstück zu {@link #join}. Unbekannte Werte (z. B. ein später entfernter Scope) fallen weg. */
    static Set<ApiTokenScope> parse(String joined) {
        Set<ApiTokenScope> result = EnumSet.noneOf(ApiTokenScope.class);
        for (String part : joined.split(" ")) {
            Arrays.stream(values()).filter(s -> s.value.equals(part)).forEach(result::add);
        }
        return result;
    }
}
