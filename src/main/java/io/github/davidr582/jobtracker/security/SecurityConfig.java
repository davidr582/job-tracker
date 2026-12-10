package io.github.davidr582.jobtracker.security;

import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Die Sicherheitsregeln der App.
 *
 * <p><b>Wie Spring Security arbeitet:</b> Jede Anfrage läuft durch eine Kette von
 * Filtern ("SecurityFilterChain"), BEVOR sie einen Controller erreicht. Ein Filter
 * liest den Header {@code Authorization: Bearer <token>}, prüft das Token und merkt
 * sich den Nutzer. Ein anderer Filter prüft dann die Regeln unten. Fehlt das Token
 * oder ist es ungültig, kommt die Anfrage nie beim Controller an.
 *
 * <p><b>Stateless:</b> Der Server merkt sich keine Sitzungen (keine Session, kein
 * Cookie). Jede Anfrage bringt ihr Token selbst mit. Dadurch kann man beliebig viele
 * Server-Instanzen nebeneinander betreiben, und ein Neustart meldet niemanden ab.
 */
@Configuration
@EnableConfigurationProperties(CorsProperties.class)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            JwtAuthenticationConverter jwtAuthenticationConverter,
                                            AuthenticationEntryPoint authenticationEntryPoint,
                                            AccessDeniedHandler accessDeniedHandler) throws Exception {
        http
                // CSRF-Schutz braucht man gegen Angriffe über Cookies. Wir nutzen keine
                // Cookies, sondern einen Header, den ein fremder Browser-Tab nicht
                // mitschicken kann. Darum ist CSRF hier überflüssig.
                .csrf(AbstractHttpConfigurer::disable)
                // CORS-Regeln aus dem Bean corsConfigurationSource unten. Spring Security
                // beantwortet damit auch die "Preflight"-Anfragen (siehe dort), noch
                // bevor ein Token verlangt wird.
                .cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Ohne Token erreichbar: Registrieren, Login, API-Doku und die
                        // interne Fehlerseite (/error, sonst würde ein 404 zu einem 401).
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        // Betrieb: Docker und der Server fragen ohne Token, ob die App läuft.
                        // Die übrigen Actuator-Endpunkte verraten Interna, darum nur für Admins.
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        // Nur für Admins
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Alles andere: nur mit gültigem Token
                        .anyRequest().authenticated())
                // "Resource Server": Die App akzeptiert JWTs als Ausweis.
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    /**
     * Fehler in den Security-Filtern passieren VOR dem Controller. Darum erreicht sie
     * unser {@code GlobalExceptionHandler} normalerweise nicht, und Spring würde eine
     * leere Antwort schicken. Mit diesem Trick reichen wir die Exception an Spring MVC
     * weiter. So bekommt auch ein 401 das gewohnte Problem-Details-JSON.
     */
    @Bean
    AuthenticationEntryPoint authenticationEntryPoint(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        return (request, response, exception) -> resolver.resolveException(request, response, null, exception);
    }

    /** Wie oben, für 403 (angemeldet, aber nicht berechtigt). */
    @Bean
    AccessDeniedHandler accessDeniedHandler(
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        return (request, response, exception) -> resolver.resolveException(request, response, null, exception);
    }

    /**
     * <b>CORS (Cross-Origin Resource Sharing).</b> Ein Browser lässt JavaScript von
     * {@code http://localhost:5173} (Frontend) nur dann mit {@code http://localhost:8080}
     * (API) sprechen, wenn die API das ausdrücklich erlaubt. Bei Anfragen mit dem
     * Authorization-Header fragt der Browser vorher mit {@code OPTIONS} nach
     * ("Preflight"): "Darf ich POST mit diesem Header schicken?" Die Antwort kommt aus
     * dieser Konfiguration.
     *
     * <p>CORS schützt die Nutzer im Browser, nicht die API selbst. Mit curl oder
     * Postman kann man die API trotzdem aufrufen. Dafür gibt es die Tokens.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE));
        // Ohne diese Zeile könnte das Frontend den Location-Header nach einem POST nicht lesen.
        config.setExposedHeaders(List.of(HttpHeaders.LOCATION));
        // Der Browser darf sich die Preflight-Antwort eine Stunde lang merken.
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    /**
     * BCrypt für Passwörter. BCrypt ist absichtlich langsam (ca. 0,1 s pro Hash) und
     * würzt jedes Passwort mit einem zufälligen "Salt". Selbst wenn jemand die
     * Datenbank stiehlt, kann er die Passwörter so nur sehr mühsam durchprobieren,
     * und zwei gleiche Passwörter ergeben trotzdem verschiedene Hashes.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
