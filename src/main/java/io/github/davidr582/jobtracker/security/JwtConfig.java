package io.github.davidr582.jobtracker.security;

import java.time.Clock;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

/**
 * Alles rund um das Erzeugen und Prüfen von JWTs.
 *
 * <p><b>Was ist ein JWT?</b> Ein "JSON Web Token" besteht aus drei Base64-Teilen,
 * getrennt durch Punkte: Header.Payload.Signatur. Der Payload enthält "Claims",
 * z. B. wer der Nutzer ist ("sub") und wann das Token abläuft ("exp"). Die
 * Signatur entsteht aus Header + Payload + unserem geheimen Schlüssel (HMAC-SHA256).
 * Ändert jemand auch nur ein Zeichen im Payload, passt die Signatur nicht mehr.
 *
 * <p>Wichtig: Der Payload ist NICHT verschlüsselt, nur signiert. Jeder kann ihn
 * lesen (z. B. auf jwt.io). Deshalb kommen keine Geheimnisse hinein.
 *
 * <p><b>Warum "selbst signiert"?</b> Oft stellt ein eigener Auth-Server (Keycloak,
 * Auth0 ...) die Tokens aus. Hier macht die App beides selbst: Sie stellt Tokens
 * beim Login aus und prüft sie bei jeder Anfrage. Das ist für ein einzelnes
 * Backend völlig in Ordnung und spart einen ganzen Server.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    /** Claim im Token, in dem die Rollen stehen, z. B. "roles": ["USER"]. */
    public static final String ROLES_CLAIM = "roles";

    private static final int MIN_KEY_BYTES = 32; // 256 Bit für HS256

    @Bean
    public SecretKey jwtSecretKey(JwtProperties properties) {
        byte[] bytes = Base64.getDecoder().decode(properties.secret());
        if (bytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException(
                    "jobtracker.jwt.secret ist zu kurz: mindestens %d Byte (256 Bit) nötig".formatted(MIN_KEY_BYTES));
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    /** Erzeugt und signiert Tokens (beim Login). */
    @Bean
    public JwtEncoder jwtEncoder(SecretKey key) {
        return NimbusJwtEncoder.withSecretKey(key).build();
    }

    /**
     * Prüft Tokens (bei jeder Anfrage): Signatur, Ablaufzeit und Aussteller.
     * Schlägt eine Prüfung fehl, antwortet die App mit 401.
     */
    @Bean
    public JwtDecoder jwtDecoder(SecretKey key, JwtProperties properties, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        // Ablaufzeit gegen die Uhr der App prüfen, nicht gegen die Systemuhr. Dieselbe
        // Uhr stellt die Tokens aus (TokenService), und in Tests ist sie fest eingestellt.
        JwtTimestampValidator timestamps = new JwtTimestampValidator();
        timestamps.setClock(clock);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestamps, new JwtIssuerValidator(properties.issuer())));
        return decoder;
    }

    /**
     * Übersetzt ein geprüftes Token in die "Authorities" von Spring Security:
     * aus "roles": ["ADMIN"] wird ROLE_ADMIN. Darauf prüft z. B. hasRole("ADMIN").
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName(ROLES_CLAIM);
        authorities.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
