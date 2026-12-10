package io.github.davidr582.jobtracker.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.davidr582.jobtracker.auth.dto.LoginRequest;
import io.github.davidr582.jobtracker.auth.dto.RegisterRequest;
import io.github.davidr582.jobtracker.auth.dto.TokenResponse;
import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceTest {

    private UserAccountRepository users;
    private PasswordEncoder passwordEncoder;
    private TokenService tokenService;
    private AuthService service;

    @BeforeEach
    void setUp() {
        users = mock(UserAccountRepository.class);
        // Echter BCrypt, aber mit Stärke 4 statt 10: 64-mal schneller, für Tests reicht das.
        passwordEncoder = spy(new BCryptPasswordEncoder(4));
        tokenService = mock(TokenService.class);
        service = new AuthService(users, passwordEncoder, tokenService);
        when(users.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void register_storesNormalizedEmailAndHashedPasswordAsUser() {
        service.register(new RegisterRequest("  Anna@Example.COM ", "geheim123"));

        ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("anna@example.com");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.USER);
        assertThat(saved.getValue().getPasswordHash())
                .isNotEqualTo("geheim123")
                .startsWith("$2a$")
                .satisfies(hash -> assertThat(passwordEncoder.matches("geheim123", hash)).isTrue());
    }

    @Test
    void register_existingEmail_throwsConflict() {
        when(users.existsByEmail("anna@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(new RegisterRequest("Anna@example.com", "geheim123")))
                .isInstanceOf(ConflictException.class);
        verify(users, never()).save(any());
    }

    @Test
    void register_passwordOver72Bytes_throwsBadRequest() {
        // 37 Zeichen, aber 74 Byte
        assertThatThrownBy(() -> service.register(new RegisterRequest("a@example.com", "ö".repeat(37))))
                .isInstanceOf(BadRequestException.class);
        verify(users, never()).save(any());
    }

    @Test
    void register_passwordOfExactly72Bytes_isAccepted() {
        service.register(new RegisterRequest("a@example.com", "ö".repeat(36)));
        verify(users).save(any());
    }

    @Test
    void login_correctPassword_issuesToken() {
        UserAccount anna = new UserAccount("anna@example.com", passwordEncoder.encode("geheim123"), Role.USER);
        when(users.findByEmail("anna@example.com")).thenReturn(Optional.of(anna));
        TokenResponse token = TokenResponse.bearer("t", 3600);
        when(tokenService.issueToken(anna)).thenReturn(token);

        assertThat(service.login(new LoginRequest("ANNA@example.com ", "geheim123"))).isEqualTo(token);
    }

    @Test
    void login_wrongPassword_throwsBadCredentials() {
        UserAccount anna = new UserAccount("anna@example.com", passwordEncoder.encode("geheim123"), Role.USER);
        when(users.findByEmail("anna@example.com")).thenReturn(Optional.of(anna));

        assertThatThrownBy(() -> service.login(new LoginRequest("anna@example.com", "falsch")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(AuthService.INVALID_CREDENTIALS);
        verify(tokenService, never()).issueToken(any());
    }

    @Test
    void login_unknownEmail_stillRunsBcrypt_andGivesSameMessage() {
        when(users.findByEmail(anyString())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(new LoginRequest("niemand@example.com", "egal")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(AuthService.INVALID_CREDENTIALS);
        // Der Vergleich läuft trotzdem, damit die Antwortzeit nichts verrät
        verify(passwordEncoder).matches(eq("egal"), anyString());
    }

    @Test
    void me_unknownId_throwsNotFound() {
        when(users.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.me(99L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
