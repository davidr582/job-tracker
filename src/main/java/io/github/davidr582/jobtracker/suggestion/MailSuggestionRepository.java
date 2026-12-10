package io.github.davidr582.jobtracker.suggestion;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MailSuggestionRepository extends JpaRepository<MailSuggestion, Long> {

    Optional<MailSuggestion> findByOwnerIdAndExternalId(Long ownerId, String externalId);

    Optional<MailSuggestion> findByIdAndOwnerId(Long id, Long ownerId);

    /** Offene Vorschläge, älteste Mail zuerst: in der Reihenfolge, in der es passiert ist. */
    List<MailSuggestion> findAllByOwnerIdAndStateOrderByReceivedAtAscIdAsc(Long ownerId, SuggestionState state);

    /** Die zuletzt erledigten, für den Abschnitt "Erledigt". */
    List<MailSuggestion> findTop10ByOwnerIdAndStateNotOrderByUpdatedAtDesc(Long ownerId, SuggestionState state);

    long countByOwnerIdAndState(Long ownerId, SuggestionState state);
}
