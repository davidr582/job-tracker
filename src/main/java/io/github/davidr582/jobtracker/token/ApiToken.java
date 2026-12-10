package io.github.davidr582.jobtracker.token;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Set;

/**
 * Ein persönliches API-Token, wie es in der Datenbank steht.
 *
 * <p><b>Das Token selbst steht hier nicht</b>, nur sein SHA-256-Hash. Stiehlt jemand
 * die Datenbank, kann er mit den Hashes nichts anfangen. Warum reicht hier SHA-256,
 * während Passwörter das langsame BCrypt brauchen? Passwörter denken sich Menschen
 * aus, sie sind kurz und erratbar, darum muss jeder Rateversuch teuer sein. Unsere
 * Tokens sind 256 Bit Zufall: Durchprobieren ist aussichtslos, egal wie schnell der
 * Hash ist. Und ein schneller Hash kostet bei jeder API-Anfrage kaum Zeit.
 *
 * <p>Keine Versionsspalte und keine Basisklasse: Ein Token wird nie bearbeitet, nur
 * angelegt, benutzt (lastUsedAt) und gelöscht.
 */
@Entity
@Table(name = "api_token")
public class ApiToken {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long ownerId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false, updatable = false, length = 20)
    private String tokenPrefix;

    @Column(nullable = false, length = 200)
    private String scopes;

    @Column(nullable = false)
    private Instant expiresAt;

    private Instant lastUsedAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected ApiToken() {
    }

    ApiToken(Long ownerId, String name, String tokenHash, String tokenPrefix, Set<ApiTokenScope> scopes,
             Instant createdAt, Instant expiresAt) {
        this.ownerId = ownerId;
        this.name = name;
        this.tokenHash = tokenHash;
        this.tokenPrefix = tokenPrefix;
        this.scopes = ApiTokenScope.join(scopes);
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    public Long getId() {
        return id;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public String getName() {
        return name;
    }

    public String getTokenPrefix() {
        return tokenPrefix;
    }

    public Set<ApiTokenScope> getScopes() {
        return ApiTokenScope.parse(scopes);
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
