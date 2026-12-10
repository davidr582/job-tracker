package io.github.davidr582.jobtracker.application;

import io.github.davidr582.jobtracker.application.dto.TagCountResponse;
import io.github.davidr582.jobtracker.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Bewerbungen")
@RestController
public class TagController {

    private final JobApplicationService service;

    public TagController(JobApplicationService service) {
        this.service = service;
    }

    @Operation(summary = "Eigene Tags mit Häufigkeit",
            description = "Häufigste zuerst. Praktisch für Auswahllisten und Filter im Frontend.")
    @GetMapping("/api/tags")
    public List<TagCountResponse> tags(@CurrentUserId Long userId) {
        return service.tags(userId);
    }
}
