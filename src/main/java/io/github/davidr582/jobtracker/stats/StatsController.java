package io.github.davidr582.jobtracker.stats;

import io.github.davidr582.jobtracker.security.CurrentUserId;
import io.github.davidr582.jobtracker.stats.dto.StatsResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Statistik", description = "Auswertungen über die eigenen Bewerbungen")
@RestController
public class StatsController {

    private final StatsService service;

    public StatsController(StatsService service) {
        this.service = service;
    }

    /**
     * {@code @Min/@Max} direkt am Parameter: Spring prüft das automatisch
     * ("Method Validation") und antwortet bei ?weeks=0 oder ?weeks=500 mit 400.
     */
    @Operation(summary = "Statistik",
            description = "Anzahl pro Status, Antwortquote, Bewerbungen pro Woche, "
                    + "Dauer bis zur ersten Rückmeldung und Erfolg nach Quelle.")
    @GetMapping("/api/stats")
    public StatsResponse stats(
            @CurrentUserId Long userId,
            @Parameter(description = "Anzahl Wochen für die Wochenübersicht (1 bis 52), inklusive der aktuellen")
            @RequestParam(defaultValue = "12") @Min(1) @Max(52) int weeks) {
        return service.stats(userId, weeks);
    }
}
