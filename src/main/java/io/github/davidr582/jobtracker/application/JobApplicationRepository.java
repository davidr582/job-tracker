package io.github.davidr582.jobtracker.application;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Datenbankzugriff für Bewerbungen.
 *
 * <p>Nur ein Interface, keine Implementierung: Spring Data JPA erzeugt beim Start
 * automatisch eine Klasse mit findAll(), findById(), save(), deleteById() usw.
 */
public interface JobApplicationRepository extends JpaRepository<JobApplication, Long> {
}
