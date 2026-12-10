package io.github.davidr582.jobtracker.token;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApiTokenRepository extends JpaRepository<ApiToken, Long> {

    /** Bei jeder API-Anfrage: Gibt es ein Token mit diesem Hash? (Der Unique-Index macht das schnell.) */
    Optional<ApiToken> findByTokenHash(String tokenHash);

    List<ApiToken> findAllByOwnerIdOrderByCreatedAtDesc(Long ownerId);

    Optional<ApiToken> findByIdAndOwnerId(Long id, Long ownerId);

    long countByOwnerId(Long ownerId);

    /**
     * Merkt sich, wann das Token zuletzt benutzt wurde. Ein gezieltes UPDATE nur
     * dieser einen Spalte statt "Entity laden, ändern, speichern": eine Abfrage statt zwei.
     */
    @Modifying
    @Query("update ApiToken t set t.lastUsedAt = :usedAt where t.id = :id")
    void markUsed(@Param("id") Long id, @Param("usedAt") Instant usedAt);
}
