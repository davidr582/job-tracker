package io.github.davidr582.jobtracker.common;

import java.io.Serial;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 409: Der Datensatz wurde geändert, seit der Client ihn geladen hat.
 *
 * <p>Das Frontend kann darauf z. B. mit "Jemand anderes hat das inzwischen
 * geändert. Neu laden?" reagieren, statt fremde Änderungen zu überschreiben.
 */
public class VersionConflictException extends ConflictException {

    @Serial
    private static final long serialVersionUID = 1L;

    private final Long sentVersion;
    private final Long currentVersion;

    public VersionConflictException(Long sentVersion, Long currentVersion) {
        super("Der Datensatz wurde inzwischen geändert (deine Version: %d, aktuelle Version: %d). Bitte neu laden."
                .formatted(sentVersion, currentVersion));
        this.sentVersion = sentVersion;
        this.currentVersion = currentVersion;
    }

    @Override
    public String title() {
        return "Zwischenzeitlich geändert";
    }

    @Override
    public Map<String, Object> details() {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("sentVersion", sentVersion);
        details.put("currentVersion", currentVersion);
        return details;
    }
}
