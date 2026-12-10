package io.github.davidr582.jobtracker.web;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Daten des Registrierungsformulars.
 *
 * <p>Eine normale Klasse mit Gettern und Settern statt eines Records: Spring füllt sie
 * Feld für Feld aus dem Formular, und bei einem Fehler zeigt das Formular die
 * eingegebenen Werte wieder an. Die Regeln entsprechen {@code RegisterRequest} der API.
 */
public class RegisterForm {

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @NotBlank
    @Size(min = 8, max = 64)
    private String password;

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}
