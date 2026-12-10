package io.github.davidr582.jobtracker.auth;

import io.github.davidr582.jobtracker.auth.dto.TokenResponse;
import io.github.davidr582.jobtracker.security.JwtConfig;
import io.github.davidr582.jobtracker.security.JwtProperties;
import io.github.davidr582.jobtracker.user.UserAccount;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/**
 * Stellt die JWTs aus.
 *
 * <p>Ein Token sieht entschlüsselt etwa so aus:
 * <pre>
 * { "iss": "job-tracker", "sub": "7", "email": "anna@example.com",
 *   "roles": ["USER"], "iat": 1765360800, "exp": 1765364400 }
 * </pre>
 * "sub" (subject) ist die Nutzer-ID. Wir nehmen die ID statt der E-Mail, weil sie
 * sich nie ändert. Die E-Mail steht nur zur Information mit drin.
 */
@Service
public class TokenService {

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final Clock clock;

    public TokenService(JwtEncoder encoder, JwtProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public TokenResponse issueToken(UserAccount user) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .issuedAt(now)
                .expiresAt(now.plus(properties.expiration()))
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim(JwtConfig.ROLES_CLAIM, List.of(user.getRole().name()))
                .build();
        // Der Header nennt den Algorithmus. Ohne diese Angabe würde Nimbus RS256
        // (mit Schlüsselpaar) erwarten und mit unserem HMAC-Schlüssel scheitern.
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return TokenResponse.bearer(token, properties.expiration().toSeconds());
    }
}
