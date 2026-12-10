package io.github.davidr582.jobtracker.user;

import io.github.davidr582.jobtracker.user.dto.UserResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Verwaltung der Nutzerkonten (bisher nur für Admins). */
@Service
@Transactional(readOnly = true)
public class UserService {

    private final UserAccountRepository repository;

    public UserService(UserAccountRepository repository) {
        this.repository = repository;
    }

    /** Alle Konten, ältestes zuerst. Ohne Passwort-Hashes, siehe UserResponse. */
    public List<UserResponse> findAll() {
        return repository.findAllByOrderByCreatedAtAsc().stream()
                .map(UserResponse::from)
                .toList();
    }
}
