package io.github.davidr582.jobtracker.token;

import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persönliche API-Tokens: anlegen, auflisten, widerrufen und bei jeder API-Anfrage prüfen.
 *
 * <p><b>Warum zusätzlich zum JWT?</b> Ein JWT bekommt man nur mit dem Passwort und es
 * gilt eine Stunde. Ein Programm, das jede Nacht läuft (z. B. ein Agent, der Mails
 * liest), müsste also das Passwort kennen. Ein API-Token ist besser:
 * <ul>
 *   <li>Es darf nur, was seine Scopes erlauben (siehe {@link ApiTokenScope}).</li>
 *   <li>Es läuft nach spätestens einem Jahr ab.</li>
 *   <li>Man kann es jederzeit einzeln widerrufen, ohne das Passwort zu ändern.</li>
 *   <li>Mit ihm kann man weder das Passwort ändern noch neue Tokens anlegen: Das geht
 *       nur in der Weboberfläche.</li>
 * </ul>
 *
 * <p><b>Aufbau eines Tokens:</b> {@code jt_} + 32 Zufallsbytes in Base64url, z. B.
 * {@code jt_q3V9...}. Das Präfix hat zwei Aufgaben: Die App erkennt daran sofort, dass
 * es kein JWT ist, und Werkzeuge wie GitHubs Secret Scanning können versehentlich
 * veröffentlichte Tokens an so einem Muster erkennen.
 */
@Service
@Transactional(readOnly = true)
public class ApiTokenService {

    public static final String PREFIX = "jt_";
    /** Erlaubte Laufzeiten in Tagen. Ein Token ohne Ablaufdatum gibt es bewusst nicht. */
    public static final List<Integer> VALIDITY_DAYS = List.of(7, 30, 90, 365);
    static final int MAX_TOKENS_PER_USER = 10;

    private static final int RANDOM_BYTES = 32;   // 256 Bit
    private static final int VISIBLE_CHARS = 9;   // "jt_" + 6 Zeichen zum Wiedererkennen
    private static final String RESOURCE_NAME = "API-Token";

    private final ApiTokenRepository repository;
    private final Clock clock;
    /** SecureRandom statt Random: kryptografisch sicherer Zufall, nicht vorhersagbar. */
    private final SecureRandom random = new SecureRandom();

    public ApiTokenService(ApiTokenRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Ein neu angelegtes Token. Den Klartext gibt es nur in diesem Moment, danach nie wieder. */
    public record CreatedToken(ApiTokenView token, String plainText) {
    }

    /** Was die Liste anzeigt: alles außer dem Token selbst. */
    public record ApiTokenView(Long id, String name, String prefix, Set<ApiTokenScope> scopes,
                               Instant createdAt, Instant expiresAt, Instant lastUsedAt, boolean expired) {

        static ApiTokenView from(ApiToken token, Instant now) {
            return new ApiTokenView(token.getId(), token.getName(), token.getTokenPrefix(), token.getScopes(),
                    token.getCreatedAt(), token.getExpiresAt(), token.getLastUsedAt(), token.isExpired(now));
        }
    }

    @Transactional
    public CreatedToken create(Long ownerId, String name, Set<ApiTokenScope> scopes, int validDays) {
        String cleanName = name == null ? "" : name.strip();
        if (cleanName.isEmpty() || cleanName.length() > 100) {
            throw new BadRequestException("Bitte einen Namen mit 1 bis 100 Zeichen angeben.");
        }
        if (scopes == null || scopes.isEmpty()) {
            throw new BadRequestException("Bitte mindestens eine Berechtigung auswählen.");
        }
        if (!VALIDITY_DAYS.contains(validDays)) {
            throw new BadRequestException("Ungültige Laufzeit.");
        }
        if (repository.countByOwnerId(ownerId) >= MAX_TOKENS_PER_USER) {
            throw new ConflictException(
                    "Höchstens %d Tokens pro Konto. Bitte zuerst ein altes widerrufen.".formatted(MAX_TOKENS_PER_USER));
        }

        byte[] bytes = new byte[RANDOM_BYTES];
        random.nextBytes(bytes);
        // Base64url: nur Buchstaben, Ziffern, "-" und "_", also ohne Sonderzeichen in URLs und Shells
        String plainText = PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        Instant now = clock.instant();
        ApiToken token = repository.save(new ApiToken(ownerId, cleanName, hash(plainText),
                plainText.substring(0, VISIBLE_CHARS), scopes, now, now.plus(Duration.ofDays(validDays))));
        return new CreatedToken(ApiTokenView.from(token, now), plainText);
    }

    public List<ApiTokenView> findAll(Long ownerId) {
        Instant now = clock.instant();
        return repository.findAllByOwnerIdOrderByCreatedAtDesc(ownerId).stream()
                .map(token -> ApiTokenView.from(token, now))
                .toList();
    }

    /** Widerrufen = löschen. Ab der nächsten Anfrage gilt das Token nicht mehr. */
    @Transactional
    public void revoke(Long ownerId, Long id) {
        repository.delete(repository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException(RESOURCE_NAME, id)));
    }

    /**
     * Prüft ein Token aus dem Authorization-Header. Leer, wenn es unbekannt oder
     * abgelaufen ist. Absichtlich ohne Begründung: Wer Tokens durchprobiert, soll nicht
     * erfahren, ob es eines "fast" gegeben hätte.
     */
    @Transactional
    public Optional<ApiTokenAuthentication> authenticate(String plainText) {
        if (!isApiToken(plainText)) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        return repository.findByTokenHash(hash(plainText))
                .filter(token -> !token.isExpired(now))
                .map(token -> {
                    repository.markUsed(token.getId(), now);
                    return new ApiTokenAuthentication(
                            new ApiTokenPrincipal(token.getOwnerId(), token.getId(), token.getName()),
                            token.getScopes().stream().map(s -> new SimpleGrantedAuthority(s.authority())).toList());
                });
    }

    public static boolean isApiToken(String token) {
        return token != null && token.startsWith(PREFIX);
    }

    static String hash(String plainText) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(plainText.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            // Jede Java-Laufzeit MUSS SHA-256 anbieten, das kann also nicht passieren.
            throw new IllegalStateException(e);
        }
    }
}
