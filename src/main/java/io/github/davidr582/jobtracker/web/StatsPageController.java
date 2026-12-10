package io.github.davidr582.jobtracker.web;

import io.github.davidr582.jobtracker.application.ApplicationSource;
import io.github.davidr582.jobtracker.application.ApplicationStatus;
import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.stats.StatsService;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse.SourceStats;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import tools.jackson.databind.json.JsonMapper;

/**
 * Statistikseite: Kennzahlen und drei Diagramme (Chart.js).
 *
 * <p>Die Zahlen kommen aus demselben {@link StatsService} wie {@code GET /api/stats}.
 * Für die Diagramme bereitet der Controller sie fertig auf: deutsche Beschriftungen
 * und Wertereihen. Das JavaScript muss dann nur noch zeichnen.
 *
 * <p><b>Wie kommen die Daten ins JavaScript?</b> Als JSON in einem {@code data-chart}-
 * Attribut am Diagramm. Ein Inline-Script ({@code <script>var data = ...</script>})
 * würde unsere Content-Security-Policy verbieten, und das ist gut so. Thymeleaf
 * maskiert den Attributwert, der Browser macht das beim Auslesen rückgängig.
 */
@Controller
public class StatsPageController {

    /** So viele Wochen zeigt das Wochendiagramm, wie die API ohne Parameter. */
    static final int WEEKS = 12;
    private static final DateTimeFormatter WEEK_LABEL = DateTimeFormatter.ofPattern("dd.MM.");

    private final StatsService statsService;
    private final MessageSource messages;
    private final JsonMapper json;

    public StatsPageController(StatsService statsService, MessageSource messages, JsonMapper json) {
        this.statsService = statsService;
        this.messages = messages;
        this.json = json;
    }

    /** Eine Datenreihe, z. B. "Rückmeldungen" mit einem Wert pro Beschriftung. */
    record Series(String label, List<Long> values) {
    }

    /** Alles, was ein Diagramm braucht: Beschriftungen der x-Achse (bzw. y bei liegenden Balken) und Reihen. */
    record ChartData(List<String> labels, List<Series> series) {
    }

    @GetMapping("/stats")
    String stats(@AuthenticationPrincipal AppUser user, Model model) {
        StatsResponse stats = statsService.stats(user.id(), WEEKS);
        model.addAttribute("stats", stats);
        model.addAttribute("weeks", WEEKS);
        model.addAttribute("weekChart", json.writeValueAsString(weekChart(stats)));
        model.addAttribute("statusChart", json.writeValueAsString(statusChart(stats)));
        model.addAttribute("sourceChart", json.writeValueAsString(sourceChart(stats)));
        return "stats";
    }

    private static ChartData weekChart(StatsResponse stats) {
        return new ChartData(
                stats.applicationsPerWeek().stream().map(w -> w.weekStart().format(WEEK_LABEL)).toList(),
                List.of(new Series("Bewerbungen", stats.applicationsPerWeek().stream()
                        .map(StatsResponse.WeekStats::count).toList())));
    }

    /** Alle Status in der Reihenfolge des Ablaufs (Merkliste … Zurückgezogen), auch die mit 0. */
    private ChartData statusChart(StatsResponse stats) {
        List<ApplicationStatus> order = Arrays.asList(ApplicationStatus.values());
        return new ChartData(
                order.stream().map(s -> label("status." + s)).toList(),
                List.of(new Series("Bewerbungen", order.stream().map(s -> stats.byStatus().get(s)).toList())));
    }

    /** Pro Quelle vier Reihen: abgeschickt, Rückmeldung, Interview, Angebot (jede eine Teilmenge der vorigen). */
    private ChartData sourceChart(StatsResponse stats) {
        List<SourceStats> rows = stats.bySource();
        return new ChartData(
                rows.stream().map(r -> sourceLabel(r.source())).toList(),
                List.of(new Series("Abgeschickt", rows.stream().map(SourceStats::applications).toList()),
                        new Series("Rückmeldung", rows.stream().map(SourceStats::responses).toList()),
                        new Series("Interview", rows.stream().map(SourceStats::interviews).toList()),
                        new Series("Angebot", rows.stream().map(SourceStats::offers).toList())));
    }

    private String sourceLabel(ApplicationSource source) {
        return source == null ? "Ohne Angabe" : label("source." + source);
    }

    private String label(String key) {
        return messages.getMessage(key, null, key, Locale.GERMAN);
    }
}
