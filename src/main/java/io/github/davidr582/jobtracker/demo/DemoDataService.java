package io.github.davidr582.jobtracker.demo;

import static io.github.davidr582.jobtracker.application.ApplicationStatus.APPLIED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.INTERVIEW;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.OFFER;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.REJECTED;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.SCREENING;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WISHLIST;
import static io.github.davidr582.jobtracker.application.ApplicationStatus.WITHDRAWN;

import io.github.davidr582.jobtracker.activity.Activity;
import io.github.davidr582.jobtracker.activity.ActivityRepository;
import io.github.davidr582.jobtracker.activity.ActivityType;
import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.application.JobApplicationRepository;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.company.CompanyRepository;
import io.github.davidr582.jobtracker.contact.Contact;
import io.github.davidr582.jobtracker.contact.ContactRepository;
import io.github.davidr582.jobtracker.interview.Interview;
import io.github.davidr582.jobtracker.interview.InterviewRepository;
import io.github.davidr582.jobtracker.interview.InterviewType;
import io.github.davidr582.jobtracker.suggestion.MailSuggestion;
import io.github.davidr582.jobtracker.suggestion.MailSuggestionRepository;
import io.github.davidr582.jobtracker.suggestion.dto.SuggestionRequest;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Legt das Demo-Konto an und füllt es mit Beispieldaten. Jeder Aufruf von
 * {@link #reset()} löscht vorher alles, was Besucher dort geändert haben.
 *
 * <p><b>Daten relativ zu heute:</b> Alle Daten sind "vor X Tagen", nicht feste
 * Kalendertage. So sieht die Demo an jedem Tag frisch aus, und das Wochendiagramm der
 * Statistik zeigt immer die letzten Wochen gefüllt.
 *
 * <p><b>Ein realistischer Verlauf:</b> Statuswechsel laufen über
 * {@link JobApplication#changeStatus}, also über dieselben Regeln wie in der App. Statt
 * der echten Uhr bekommt die Methode eine feste Uhr, die auf den gewünschten Tag
 * zeigt ({@link Clock#fixed}). Dafür hatten wir die Uhr ja als Parameter eingeführt.
 *
 * <p><b>Kein Passwort:</b> Das Demo-Konto bekommt den Hash eines zufälligen Passworts,
 * das niemand kennt. Hinein kommt man nur über den Knopf "Demo ausprobieren"
 * ({@link DemoLoginController}), nicht per Login-Formular oder API.
 */
@Service
@ConditionalOnBooleanProperty("jobtracker.demo.enabled")
public class DemoDataService {

    private static final Logger log = LoggerFactory.getLogger(DemoDataService.class);
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    private final String email;
    private final UserAccountRepository users;
    private final CompanyRepository companies;
    private final ContactRepository contacts;
    private final JobApplicationRepository applications;
    private final InterviewRepository interviews;
    private final ActivityRepository activities;
    private final MailSuggestionRepository suggestions;
    private final PasswordEncoder passwordEncoder;
    private final JdbcClient jdbc;
    private final Clock clock;

    public DemoDataService(@Value("${jobtracker.demo.email}") String email, UserAccountRepository users,
                           CompanyRepository companies, ContactRepository contacts,
                           JobApplicationRepository applications, InterviewRepository interviews,
                           ActivityRepository activities, MailSuggestionRepository suggestions,
                           PasswordEncoder passwordEncoder, JdbcClient jdbc, Clock clock) {
        this.email = email;
        this.users = users;
        this.companies = companies;
        this.contacts = contacts;
        this.applications = applications;
        this.interviews = interviews;
        this.activities = activities;
        this.suggestions = suggestions;
        this.passwordEncoder = passwordEncoder;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public String email() {
        return email;
    }

    /** Alles in EINER Transaktion: Entweder ist danach der komplette neue Stand da oder der alte bleibt. */
    @Transactional
    public void reset() {
        UserAccount demo = users.findByEmail(email).orElseGet(() -> users.save(
                new UserAccount(email, passwordEncoder.encode(UUID.randomUUID().toString()), Role.USER)));
        Long owner = demo.getId();

        // Direkt per SQL löschen: Historie, Tags, Interviews, Aktivitäten und Kontakte hängen mit
        // ON DELETE CASCADE dran und verschwinden in der Datenbank gleich mit.
        int deleted = jdbc.sql("DELETE FROM job_application WHERE owner_id = ?").param(owner).update();
        jdbc.sql("DELETE FROM company WHERE owner_id = ?").param(owner).update();
        // Tokens kann man im Demo-Konto zwar nicht anlegen; sicher ist sicher.
        jdbc.sql("DELETE FROM api_token WHERE owner_id = ?").param(owner).update();
        jdbc.sql("DELETE FROM mail_suggestion WHERE owner_id = ?").param(owner).update();

        createSampleData(owner, LocalDate.now(clock.withZone(ZONE)));
        log.info("Demo-Konto zurückgesetzt ({} Bewerbungen gelöscht, Beispieldaten neu angelegt)", deleted);
    }

    // ------------------------------------------------------------------ Beispieldaten
    // Alle Firmen, Personen und Stellen sind frei erfunden.

    private void createSampleData(Long owner, LocalDate today) {
        Company nordlicht = company(owner, "Nordlicht Software GmbH", "https://example.com/nordlicht", "Hamburg");
        Company bergwerk = company(owner, "Bergwerk Digital AG", "https://example.com/bergwerk", "München");
        Company kaffeebohne = company(owner, "Kaffeebohne Labs", null, "Berlin (remote möglich)");
        Company rheinblick = company(owner, "Rheinblick Versicherung", "https://example.com/rheinblick", "Köln");
        Company elbtal = company(owner, "Elbtal Logistik GmbH", "https://example.com/elbtal", "Dresden");
        Company hafenkante = company(owner, "Hafenkante Health", "https://example.com/hafenkante", "Bremen");
        Company spreewerk = company(owner, "Spreewerk Mobility", null, "Leipzig");

        contacts.saveAll(List.of(
                new Contact(nordlicht, "Jana Petersen", "Recruiterin", "jana.petersen@example.com",
                        "+49 40 123456", "Sehr schnelle Rückmeldungen"),
                new Contact(nordlicht, "Malte Jensen", "Teamlead Backend", null, null, null),
                new Contact(bergwerk, "Tobias Huber", "Head of Engineering", "t.huber@example.com", null, null),
                new Contact(rheinblick, "Sabine Krämer", "HR Business Partner", "sabine.kraemer@example.com",
                        "+49 221 987654", "Ansprechpartnerin für das Angebot")));

        JobApplication juniorJava = application(nordlicht, "Junior Java Developer", ApplicationSource.LINKEDIN,
                "https://example.com/jobs/nordlicht-junior", "Zweites Gespräch mit dem Teamlead steht an.",
                List.of("java", "spring", "hamburg"));
        steps(juniorJava, today, step(APPLIED, 38), step(SCREENING, 31), step(INTERVIEW, 24));

        JobApplication backend = application(nordlicht, "Backend Engineer (m/w/d)", ApplicationSource.COMPANY_WEBSITE,
                null, "Absage nach der Coding-Challenge. Feedback: Tests ausführlicher schreiben.",
                List.of("java", "backend"));
        steps(backend, today, step(APPLIED, 70), step(INTERVIEW, 60), step(REJECTED, 52));

        JobApplication swJava = application(bergwerk, "Softwareentwickler Java", ApplicationSource.JOB_BOARD,
                "https://example.com/jobs/bergwerk-java", null, List.of("java", "münchen"));
        steps(swJava, today, step(APPLIED, 12));

        JobApplication springBoot = application(bergwerk, "Spring Boot Developer", ApplicationSource.RECRUITER,
                null, "Telefonat mit der Recruiterin war gut, Unterlagen liegen beim Fachbereich.",
                List.of("spring", "kubernetes"));
        steps(springBoot, today, step(APPLIED, 25), step(SCREENING, 16));

        application(kaffeebohne, "Junior Backend Dev", null, "https://example.com/jobs/kaffeebohne",
                "Startup, 100 % remote möglich. Anschreiben noch anpassen.", List.of("remote", "startup"));

        JobApplication versicherung = application(rheinblick, "Java-Entwickler Versicherungssysteme",
                ApplicationSource.REFERRAL, null, "Angebot liegt vor, Rückmeldung bis Ende nächster Woche.",
                List.of("java", "köln"));
        steps(versicherung, today, step(APPLIED, 55), step(SCREENING, 47), step(INTERVIEW, 40), step(OFFER, 9));

        JobApplication logistik = application(elbtal, "Java Developer Logistikplattform", ApplicationSource.JOB_BOARD,
                null, null, List.of("java"));
        steps(logistik, today, step(APPLIED, 45), step(REJECTED, 33));

        JobApplication trainee = application(elbtal, "Trainee Softwareentwicklung", ApplicationSource.UNSOLICITED,
                null, "Initiativbewerbung über das Karriereportal.", List.of("trainee"));
        steps(trainee, today, step(APPLIED, 20));

        JobApplication kotlin = application(hafenkante, "Backend Developer Kotlin/Java", ApplicationSource.LINKEDIN,
                null, "Zurückgezogen: Das Angebot von Rheinblick passt besser.", List.of("kotlin", "java"));
        steps(kotlin, today, step(APPLIED, 30), step(SCREENING, 23), step(WITHDRAWN, 8));

        JobApplication fullstack = application(hafenkante, "Fullstack Java/Angular", ApplicationSource.LINKEDIN,
                null, null, List.of("java", "angular"));
        steps(fullstack, today, step(APPLIED, 63), step(SCREENING, 56), step(REJECTED, 49));

        JobApplication juniorSe = application(spreewerk, "Junior Software Engineer", ApplicationSource.COMPANY_WEBSITE,
                "https://example.com/jobs/spreewerk", null, List.of("java", "leipzig"));
        steps(juniorSe, today, step(APPLIED, 6));

        application(spreewerk, "Platform Engineer (Junior)", null, null, "Erst Kubernetes-Grundlagen auffrischen.",
                List.of("kubernetes", "leipzig"));

        interviews.saveAll(List.of(
                new Interview(juniorJava, at(today.minusDays(20), 14), InterviewType.PHONE, null,
                        "Kennenlernen mit Jana Petersen"),
                new Interview(juniorJava, at(today.plusDays(3), 10), InterviewType.VIDEO, "Teams-Link per Mail",
                        "Fachgespräch mit dem Teamlead, Fragen zu Spring vorbereiten"),
                new Interview(versicherung, at(today.minusDays(40), 11), InterviewType.ON_SITE, "Köln, Rheinufer 1",
                        null),
                new Interview(versicherung, at(today.minusDays(14), 9), InterviewType.TECHNICAL, null,
                        "Live-Coding: REST-API mit Tests"),
                new Interview(backend, at(today.minusDays(58), 15), InterviewType.TECHNICAL, null,
                        "Coding-Challenge besprochen")));

        activities.saveAll(List.of(
                new Activity(juniorJava, today.minusDays(18), ActivityType.EMAIL,
                        "Dank für das Kennenlernen geschickt, Termin fürs Fachgespräch angefragt"),
                new Activity(juniorJava, today.minusDays(5), ActivityType.CALL,
                        "Jana Petersen: Fachgespräch kommt, Einladung per Mail"),
                new Activity(versicherung, today.minusDays(7), ActivityType.FOLLOW_UP,
                        "Nach dem Live-Coding per Mail nach dem Stand gefragt"),
                new Activity(juniorSe, today.minusDays(4), ActivityType.NOTE,
                        "Firma nutzt Kotlin im Backend, vorher anschauen")));

        // Drei offene Vorschläge "aus Mails", damit die Seite "Aus Mails" etwas zeigt:
        // eine Einladung und eine Absage zu bestehenden Bewerbungen, dazu eine neue Bewerbung.
        suggestions.saveAll(List.of(
                suggestion(owner, "demo-mail-1", today.minusDays(2), 10, "Eingangsbestätigung Ihrer Bewerbung",
                        "Alsterwerk Consulting GmbH", "Java Backend Developer (Junior)", APPLIED, null, null,
                        ApplicationSource.JOB_BOARD, "Automatische Eingangsbestätigung über das Bewerberportal."),
                suggestion(owner, "demo-mail-2", today.minusDays(1), 9, "Einladung zum Vorstellungsgespräch",
                        "Bergwerk Digital", "Softwareentwickler Java", INTERVIEW, at(today.plusDays(6), 11),
                        InterviewType.VIDEO, null,
                        "Einladung zum Video-Interview mit Tobias Huber, 45 Minuten über Teams."),
                suggestion(owner, "demo-mail-3", today.minusDays(1), 16, "Ihre Bewerbung bei Spreewerk Mobility",
                        "Spreewerk Mobility", "Junior Software Engineer", REJECTED, null, null, null,
                        "Absage nach Sichtung der Unterlagen, das Profil wird für spätere Stellen vorgemerkt.")));
    }

    private static MailSuggestion suggestion(Long owner, String mailId, LocalDate received, int hour, String subject,
                                             String company, String position, ApplicationStatus status,
                                             Instant interviewAt, InterviewType interviewType,
                                             ApplicationSource source, String summary) {
        return new MailSuggestion(owner, new SuggestionRequest(mailId, offset(at(received, hour)), subject, null,
                company, position, status, null, offset(interviewAt), interviewType, source, null, summary));
    }

    private static OffsetDateTime offset(Instant instant) {
        return instant == null ? null : instant.atZone(ZONE).toOffsetDateTime();
    }

    private Company company(Long owner, String name, String website, String location) {
        return companies.save(new Company(owner, name, website, location));
    }

    /** Eine neue Bewerbung auf der Merkliste; {@link #steps} bringt sie danach weiter. */
    private JobApplication application(Company company, String position, ApplicationSource source,
                                       String jobUrl, String notes, List<String> tags) {
        JobApplication app = new JobApplication(position, company, WISHLIST, jobUrl, null, notes);
        app.setSource(source);
        app.replaceTags(tags);
        return applications.save(app);
    }

    /** Ein Statuswechsel "vor X Tagen". */
    private record Step(ApplicationStatus target, int daysAgo) {
    }

    private static Step step(ApplicationStatus target, int daysAgo) {
        return new Step(target, daysAgo);
    }

    /**
     * Statuswechsel mit Datum, z. B. {@code steps(app, today, step(APPLIED, 38), step(SCREENING, 31))}:
     * vor 38 Tagen beworben, vor 31 Tagen in die Vorauswahl. Der erste Schritt auf
     * "Beworben" setzt auch das Bewerbungsdatum (Regel in der Entity).
     */
    private static void steps(JobApplication app, LocalDate today, Step... steps) {
        for (Step step : steps) {
            app.changeStatus(step.target(), Clock.fixed(at(today.minusDays(step.daysAgo()), 10), ZONE));
        }
    }

    private static Instant at(LocalDate day, int hour) {
        return day.atTime(hour, 0).atZone(ZONE).toInstant();
    }
}
