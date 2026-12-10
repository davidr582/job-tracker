package io.github.davidr582.jobtracker.suggestion;

import io.github.davidr582.jobtracker.application.ApplicationFilter;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.application.JobApplication;
import io.github.davidr582.jobtracker.application.JobApplicationService;
import io.github.davidr582.jobtracker.application.dto.ApplicationResponse;
import io.github.davidr582.jobtracker.application.dto.CreateApplicationRequest;
import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.Company;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.interview.InterviewService;
import io.github.davidr582.jobtracker.interview.InterviewType;
import io.github.davidr582.jobtracker.interview.dto.InterviewRequest;
import io.github.davidr582.jobtracker.suggestion.dto.SuggestionRequest;
import io.github.davidr582.jobtracker.suggestion.dto.SuggestionResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Vorschläge aus Mails: einreichen (Agent), anzeigen, übernehmen oder verwerfen (Mensch).
 *
 * <p><b>Idempotent einreichen:</b> Ein Agent läuft z. B. jede Nacht und sieht dabei
 * oft dieselben Mails wieder. Reicht er eine Mail ein zweites Mal ein, gibt es keinen
 * zweiten Vorschlag, sondern den alten zurück. Darum darf er einfach "alles der letzten
 * Tage" schicken, ohne sich selbst merken zu müssen, was er schon kannte.
 */
@Service
@Transactional(readOnly = true)
public class SuggestionService {

    private static final String RESOURCE_NAME = "Vorschlag";
    /** Dieses Tag bekommen Bewerbungen, die aus einer Mail entstanden sind. */
    static final String MAIL_TAG = "aus-mail";

    private final MailSuggestionRepository repository;
    private final JobApplicationService applications;
    private final CompanyService companies;
    private final InterviewService interviews;
    private final Clock clock;

    public SuggestionService(MailSuggestionRepository repository, JobApplicationService applications,
                             CompanyService companies, InterviewService interviews, Clock clock) {
        this.repository = repository;
        this.applications = applications;
        this.companies = companies;
        this.interviews = interviews;
        this.clock = clock;
    }

    /** @param created {@code false}, wenn es die Mail schon gab (dann 200 statt 201) */
    public record SubmitResult(SuggestionResponse suggestion, boolean created) {
    }

    /** Eine Bewerbung, in die man den Vorschlag übernehmen könnte. */
    public record Candidate(Long applicationId, String position, String companyName, ApplicationStatus status,
                            boolean statusApplies) {
    }

    /**
     * Ein offener Vorschlag für die Seite "Aus Mails".
     *
     * @param matches       passende Bewerbungen (gleiche Firma), beste zuerst
     * @param others        alle übrigen Bewerbungen, falls der Agent die Firma falsch erkannt hat
     * @param defaultTarget vorausgewählte Bewerbung, {@code null} = "neue Bewerbung anlegen"
     */
    public record PendingSuggestion(MailSuggestion suggestion, List<Candidate> matches, List<Candidate> others,
                                    Long defaultTarget) {
    }

    /**
     * Ergebnis von "Übernehmen".
     *
     * @param skippedFrom gesetzt, wenn der Status NICHT geändert wurde, weil der Wechsel
     *                    von diesem Status aus nicht erlaubt ist (z. B. nach einer Absage)
     */
    public record AcceptResult(Long applicationId, boolean created, ApplicationStatus skippedFrom,
                               ApplicationStatus suggested) {
    }

    // ------------------------------------------------------------------ API (Agent)

    @Transactional
    public SubmitResult submit(Long ownerId, SuggestionRequest request) {
        return repository.findByOwnerIdAndExternalId(ownerId, request.externalId().strip())
                .map(existing -> new SubmitResult(SuggestionResponse.from(existing), false))
                .orElseGet(() -> new SubmitResult(
                        SuggestionResponse.from(repository.save(new MailSuggestion(ownerId, request))), true));
    }

    public List<SuggestionResponse> findAll(Long ownerId, SuggestionState state) {
        return repository.findAllByOwnerIdAndStateOrderByReceivedAtAscIdAsc(ownerId, state).stream()
                .map(SuggestionResponse::from)
                .toList();
    }

    public SuggestionResponse findById(Long ownerId, Long id) {
        return SuggestionResponse.from(getEntity(ownerId, id));
    }

    // ------------------------------------------------------------------ Seite "Aus Mails"

    public long countPending(Long ownerId) {
        return repository.countByOwnerIdAndState(ownerId, SuggestionState.PENDING);
    }

    public List<MailSuggestion> recentlyHandled(Long ownerId) {
        return repository.findTop10ByOwnerIdAndStateNotOrderByUpdatedAtDesc(ownerId, SuggestionState.PENDING);
    }

    /** Alle offenen Vorschläge, jeweils mit den Bewerbungen, die dazu passen könnten. */
    public List<PendingSuggestion> pending(Long ownerId) {
        List<MailSuggestion> open = repository.findAllByOwnerIdAndStateOrderByReceivedAtAscIdAsc(
                ownerId, SuggestionState.PENDING);
        if (open.isEmpty()) {
            return List.of();
        }
        // Einmal alle Bewerbungen laden statt einmal pro Vorschlag; zuletzt geänderte zuerst
        List<ApplicationResponse> all = applications.findAll(ownerId, new ApplicationFilter(null, null, null, null),
                Pageable.unpaged(Sort.by(Sort.Direction.DESC, "updatedAt"))).getContent();
        return open.stream().map(suggestion -> withCandidates(suggestion, all)).toList();
    }

    private static PendingSuggestion withCandidates(MailSuggestion suggestion, List<ApplicationResponse> all) {
        record Scored(ApplicationResponse app, int score) {
        }
        List<Scored> scored = all.stream()
                .map(app -> new Scored(app, score(suggestion, app)))
                .toList();
        // Stabile Sortierung: Bei gleicher Punktzahl bleibt "zuletzt geändert zuerst"
        List<Candidate> matches = scored.stream()
                .filter(s -> s.score() > 0)
                .sorted(Comparator.comparingInt(Scored::score).reversed())
                .map(s -> candidate(suggestion, s.app()))
                .toList();
        Set<Long> matchIds = matches.stream().map(Candidate::applicationId).collect(Collectors.toSet());
        List<Candidate> others = all.stream()
                .filter(app -> !matchIds.contains(app.id()))
                .sorted(Comparator.comparing((ApplicationResponse app) -> app.company().name(),
                        String.CASE_INSENSITIVE_ORDER).thenComparing(ApplicationResponse::position))
                .map(app -> candidate(suggestion, app))
                .toList();
        return new PendingSuggestion(suggestion, matches, others, defaultTarget(suggestion, matches));
    }

    /**
     * Welche Bewerbung soll vorausgewählt sein? Meist die beste Übereinstimmung. Ausnahme:
     * Die Firma passt, die Stelle aber deutlich nicht, und der Vorschlag passt auch sonst
     * nicht zu ihr. Typischer Fall: eine zweite Bewerbung bei derselben Firma. Dann ist
     * "Neue Bewerbung anlegen" die bessere Vorauswahl, sonst landen zwei Bewerbungen in einer.
     */
    static Long defaultTarget(MailSuggestion suggestion, List<Candidate> matches) {
        if (matches.isEmpty()) {
            return null;
        }
        Candidate best = matches.getFirst();
        boolean otherPosition = positionScore(suggestion.getPosition(), best.position()) == 0
                && normalizePosition(suggestion.getPosition()) != null
                && normalizePosition(best.position()) != null;
        // Eine Eingangsbestätigung zu einer anderen Stelle ist fast immer eine neue Bewerbung;
        // ein Statuswechsel, der gar nicht möglich wäre, spricht ebenfalls dagegen.
        boolean looksNew = suggestion.getStatus() == ApplicationStatus.APPLIED || !best.statusApplies();
        return otherPosition && looksNew ? null : best.applicationId();
    }

    /**
     * Wie gut passt eine Bewerbung zum Vorschlag? 0 = gar nicht (andere Firma). Die
     * Firma zählt am meisten, dann die Position, dann ob der Statuswechsel überhaupt
     * möglich wäre (eine schon abgesagte Bewerbung bekommt selten noch eine Einladung).
     */
    static int score(MailSuggestion suggestion, ApplicationResponse app) {
        int company = CompanyNameMatcher.score(suggestion.getCompanyName(), app.company().name());
        if (company == 0) {
            return 0;
        }
        int score = company * 10;
        score += positionScore(suggestion.getPosition(), app.position());
        if (statusApplies(app.status(), suggestion.getStatus())) {
            score += 2;
        }
        return score;
    }

    /** 5 = gleiche Stelle, 3 = eine enthält die andere, 0 = andere oder unbekannte Stelle. */
    static int positionScore(String wanted, String actual) {
        String a = normalizePosition(wanted);
        String b = normalizePosition(actual);
        if (a == null || b == null) {
            return 0;
        }
        if (a.equals(b)) {
            return 5;
        }
        return a.contains(b) || b.contains(a) ? 3 : 0;
    }

    /**
     * Kleinbuchstaben, ohne Klammerzusätze wie "(m/w/d)" oder "(Junior)" und ohne doppelte
     * Leerzeichen. So gilt "DevSecOps Engineer (m/w/d)" als dieselbe Stelle wie
     * "DevSecOps Engineer". {@code null}, wenn nichts übrig bleibt.
     */
    static String normalizePosition(String position) {
        if (position == null) {
            return null;
        }
        String result = position.toLowerCase(Locale.ROOT)
                .replaceAll("\\([^)]*\\)", " ")
                .replaceAll("\\s+", " ")
                .strip();
        return result.isEmpty() ? null : result;
    }

    private static Candidate candidate(MailSuggestion suggestion, ApplicationResponse app) {
        return new Candidate(app.id(), app.position(), app.company().name(), app.status(),
                statusApplies(app.status(), suggestion.getStatus()));
    }

    private static boolean statusApplies(ApplicationStatus current, ApplicationStatus suggested) {
        return current == suggested || current.canTransitionTo(suggested);
    }

    // ------------------------------------------------------------------ Entscheiden

    /**
     * Übernimmt einen Vorschlag.
     *
     * @param targetApplicationId bestehende Bewerbung oder {@code null} für "neu anlegen"
     * @param position            nur für eine neue Bewerbung: Position, falls der Nutzer
     *                            sie geändert oder ergänzt hat
     */
    @Transactional
    public AcceptResult accept(Long ownerId, Long id, Long targetApplicationId, String position) {
        MailSuggestion suggestion = getEntity(ownerId, id);
        // Statuswechsel mit dem Datum der Mail, nicht dem des Klicks: So stimmen
        // Historie und Statistik ("Tage bis zur Antwort"), auch wenn man erst Tage später klickt.
        Instant now = clock.instant();
        Instant happenedAt = suggestion.getReceivedAt() == null || suggestion.getReceivedAt().isAfter(now)
                ? now : suggestion.getReceivedAt();

        AcceptResult result = targetApplicationId != null
                ? applyToExisting(ownerId, suggestion, targetApplicationId, happenedAt)
                : createNew(ownerId, suggestion, position, happenedAt);

        addInterviewIfNew(ownerId, result.applicationId(), suggestion);
        suggestion.accept(result.applicationId());
        return result;
    }

    @Transactional
    public void dismiss(Long ownerId, Long id) {
        getEntity(ownerId, id).dismiss();
    }

    private AcceptResult applyToExisting(Long ownerId, MailSuggestion suggestion, Long applicationId,
                                         Instant happenedAt) {
        JobApplication app = applications.getEntity(ownerId, applicationId);
        ApplicationStatus current = app.getStatus();
        if (!statusApplies(current, suggestion.getStatus())) {
            // Kein Fehler: Der Termin oder die Verknüpfung kann trotzdem nützlich sein.
            return new AcceptResult(app.getId(), false, current, suggestion.getStatus());
        }
        app.changeStatus(suggestion.getStatus(), Clock.fixed(happenedAt, clock.getZone()));
        return new AcceptResult(app.getId(), false, null, suggestion.getStatus());
    }

    private AcceptResult createNew(Long ownerId, MailSuggestion suggestion, String position, Instant happenedAt) {
        String finalPosition = Stream.of(position, suggestion.getPosition())
                .filter(p -> p != null && !p.isBlank())
                .map(String::strip)
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Für eine neue Bewerbung fehlt die Position."));
        if (finalPosition.length() > 255) {
            throw new BadRequestException("Die Position ist zu lang (höchstens 255 Zeichen).");
        }
        Company company = companies.findOrCreate(ownerId, suggestion.getCompanyName());
        LocalDate appliedOn = suggestion.getAppliedOn() != null || suggestion.getStatus() == ApplicationStatus.WISHLIST
                ? suggestion.getAppliedOn()
                : LocalDate.ofInstant(happenedAt, clock.getZone());

        ApplicationResponse created = applications.create(ownerId, new CreateApplicationRequest(
                finalPosition, company.getId(), suggestion.getStatus(), suggestion.getSource(),
                suggestion.getJobUrl(), appliedOn, notesFor(suggestion), Set.of(MAIL_TAG)));
        return new AcceptResult(created.id(), true, null, suggestion.getStatus());
    }

    /** Termin aus der Mail eintragen, außer es gibt ihn (gleiche Uhrzeit) schon. */
    private void addInterviewIfNew(Long ownerId, Long applicationId, MailSuggestion suggestion) {
        Instant at = suggestion.getInterviewAt();
        if (at == null || interviews.findAll(ownerId, applicationId).stream()
                .anyMatch(existing -> existing.scheduledAt().equals(at))) {
            return;
        }
        InterviewType type = suggestion.getInterviewType() != null ? suggestion.getInterviewType() : InterviewType.OTHER;
        interviews.create(ownerId, applicationId, new InterviewRequest(
                OffsetDateTime.ofInstant(at, ZoneOffset.UTC), type, null, suggestion.getSubject(), null));
    }

    private static String notesFor(MailSuggestion suggestion) {
        List<String> lines = new ArrayList<>();
        if (suggestion.getSubject() != null && !suggestion.getSubject().isBlank()) {
            lines.add("Aus Mail: " + suggestion.getSubject().strip());
        }
        if (suggestion.getSummary() != null && !suggestion.getSummary().isBlank()) {
            lines.add(suggestion.getSummary().strip());
        }
        return lines.isEmpty() ? null : String.join("\n", lines);
    }

    private MailSuggestion getEntity(Long ownerId, Long id) {
        return repository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id));
    }
}
