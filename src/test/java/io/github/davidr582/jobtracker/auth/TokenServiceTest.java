package io.github.davidr582.jobtracker.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.davidr582.jobtracker.auth.dto.TokenResponse;
import io.github.davidr582.jobtracker.security.JwtConfig;
import io.github.davidr582.jobtracker.security.JwtProperties;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Prüft Ausstellen UND Prüfen zusammen ("Roundtrip"), ganz ohne Spring-Kontext:
 * Wir rufen die @Bean-Methoden von JwtConfig einfach selbst auf.
 */
class TokenServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
    private static final JwtProperties PROPERTIES = new JwtProperties(
            "dTvT5JFMNhkha3dQDs74dVTKlpkSHeVpoMlX++lbOOE=", Duration.ofHours(1), "job-tracker");

    private final JwtConfig config = new JwtConfig();
    private final SecretKey key = config.jwtSecretKey(PROPERTIES);

    private static UserAccount user(long id, Role role) {
        UserAccount user = new UserAccount("anna@example.com", "hash", role);
        // Die ID vergibt sonst die Datenbank; im Unit-Test setzen wir sie von Hand.
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private TokenResponse issueAt(Instant time, UserAccount user) {
        return new TokenService(config.jwtEncoder(key), PROPERTIES, Clock.fixed(time, ZoneOffset.UTC))
                .issueToken(user);
    }

    private JwtDecoder decoderAt(Instant time) {
        return config.jwtDecoder(key, PROPERTIES, Clock.fixed(time, ZoneOffset.UTC));
    }

    @Test
    void issuedToken_canBeDecoded_andContainsUserData() {
        TokenResponse token = issueAt(NOW, user(7, Role.ADMIN));

        Jwt jwt = decoderAt(NOW.plusSeconds(60)).decode(token.accessToken());

        assertThat(jwt.getSubject()).isEqualTo("7");
        assertThat(jwt.getClaimAsString("email")).isEqualTo("anna@example.com");
        assertThat(jwt.getClaimAsStringList("roles")).isEqualTo(List.of("ADMIN"));
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("job-tracker");
        assertThat(jwt.getExpiresAt()).isEqualTo(NOW.plus(Duration.ofHours(1)));
        assertThat(token.tokenType()).isEqualTo("Bearer");
        assertThat(token.expiresIn()).isEqualTo(3600);
    }

    @Test
    void expiredToken_isRejected() {
        TokenResponse token = issueAt(NOW, user(7, Role.USER));

        // Zwei Stunden später: abgelaufen (Spring erlaubt 60 Sekunden Toleranz für Uhrabweichungen)
        assertThatThrownBy(() -> decoderAt(NOW.plus(Duration.ofHours(2))).decode(token.accessToken()))
                .isInstanceOf(JwtValidationException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void tokenFromOtherIssuer_isRejected() {
        JwtProperties other = new JwtProperties(PROPERTIES.secret(), PROPERTIES.expiration(), "fremde-app");
        String token = new TokenService(config.jwtEncoder(key), other, Clock.fixed(NOW, ZoneOffset.UTC))
                .issueToken(user(7, Role.USER)).accessToken();

        assertThatThrownBy(() -> decoderAt(NOW).decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void tooShortSecret_failsAtStartup() {
        JwtProperties weak = new JwtProperties("c2hvcnQ=", Duration.ofHours(1), "job-tracker"); // "short"
        assertThatThrownBy(() -> config.jwtSecretKey(weak))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("zu kurz");
    }
}
