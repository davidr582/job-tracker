package io.github.davidr582.jobtracker.security;

import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import io.github.davidr582.jobtracker.token.ApiTokenAuthenticationProvider;
import io.github.davidr582.jobtracker.token.ApiTokenScope;
import io.github.davidr582.jobtracker.token.ApiTokenService;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.BearerTokenAuthenticationToken;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationProvider;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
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
 * <p><b>Zwei Ketten für zwei Arten von Clients:</b>
 * <ul>
 *   <li><b>API</b> ({@code /api/**}, Swagger, Actuator): Programme wie das Frontend
 *       eines anderen Entwicklers oder curl. Ausweis ist ein JWT oder ein persönliches
 *       API-Token ({@code jt_...}) im Header.
 *       <i>Stateless</i>: Der Server merkt sich keine Sitzungen, jede Anfrage bringt
 *       ihr Token selbst mit.</li>
 *   <li><b>Weboberfläche</b> (alles andere): Menschen im Browser. Login per Formular,
 *       danach merkt sich der Server die Sitzung ("Session"), der Browser schickt
 *       ein Session-Cookie mit. Weil der Browser Cookies <i>automatisch</i> mitschickt,
 *       braucht diese Kette den CSRF-Schutz (siehe dort).</li>
 * </ul>
 * Spring prüft die Ketten in der Reihenfolge von {@code @Order}: Passt der
 * {@code securityMatcher} der API-Kette, gilt sie, sonst die Web-Kette.
 */
@Configuration
@EnableConfigurationProperties(CorsProperties.class)
public class SecurityConfig {

    /** Pfade, für die die API-Kette zuständig ist. */
    static final String[] API_PATHS = {
            "/api/**", "/actuator/**", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"
    };

    /** Nutzer, die sich mit Passwort angemeldet haben (JWT), haben eine dieser Rollen. */
    private static final String[] ROLES = {"ROLE_USER", "ROLE_ADMIN"};

    @Bean
    @Order(1)
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
                                            JwtDecoder jwtDecoder,
                                            JwtAuthenticationConverter jwtAuthenticationConverter,
                                            ApiTokenService apiTokenService,
                                            AuthenticationEntryPoint authenticationEntryPoint,
                                            AccessDeniedHandler accessDeniedHandler) throws Exception {
        AuthenticationManager bearerTokens = bearerTokenAuthenticationManager(
                jwtDecoder, jwtAuthenticationConverter, new ApiTokenAuthenticationProvider(apiTokenService));
        http
                .securityMatcher(API_PATHS)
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
                        // Ohne Token erreichbar: Registrieren, Login und die API-Doku.
                        // (Die interne Fehlerseite /error gibt die Web-Kette frei.)
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // Betrieb: Docker und der Server fragen ohne Token, ob die App läuft.
                        // Die übrigen Actuator-Endpunkte verraten Interna, darum nur für Admins.
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        // Nur für Admins
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        // Persönliche API-Tokens haben keine Rolle, nur Scopes. Sie kommen
                        // NUR an die Endpunkte, die ihr Scope ausdrücklich freigibt:
                        .requestMatchers(HttpMethod.POST, "/api/suggestions")
                        .hasAnyAuthority(withRoles(ApiTokenScope.SUGGESTIONS_WRITE))
                        .requestMatchers(HttpMethod.GET, "/api/applications/**", "/api/companies/**")
                        .hasAnyAuthority(withRoles(ApiTokenScope.APPLICATIONS_READ))
                        // Alles andere: nur mit Passwort-Anmeldung (JWT), also mit Rolle.
                        // Ein API-Token bekommt hier 403, z. B. bei DELETE oder /api/auth/me.
                        .anyRequest().hasAnyAuthority(ROLES))
                // "Resource Server": Die App akzeptiert Bearer-Tokens als Ausweis.
                // Welche Art (JWT oder API-Token), entscheidet der Manager unten.
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationManagerResolver(request -> bearerTokens)
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    /**
     * Prüft das Token aus {@code Authorization: Bearer ...}. Beginnt es mit {@code jt_},
     * ist es ein persönliches API-Token (Datenbank-Abfrage), sonst ein JWT (Signatur
     * prüfen, keine Datenbank nötig). Ein {@link AuthenticationManager} ist nur eine
     * Funktion "ungeprüfte Anmeldung rein, geprüfte raus (oder Exception)", darum
     * reicht hier ein Lambda.
     */
    private static AuthenticationManager bearerTokenAuthenticationManager(
            JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtAuthenticationConverter,
            ApiTokenAuthenticationProvider apiTokenProvider) {
        JwtAuthenticationProvider jwtProvider = new JwtAuthenticationProvider(jwtDecoder);
        jwtProvider.setJwtAuthenticationConverter(jwtAuthenticationConverter);
        return authentication -> {
            String token = ((BearerTokenAuthenticationToken) authentication).getToken();
            return ApiTokenService.isApiToken(token)
                    ? apiTokenProvider.authenticate(authentication)
                    : jwtProvider.authenticate(authentication);
        };
    }

    /** Die Rollen der Passwort-Anmeldung plus der Scope eines API-Tokens. */
    private static String[] withRoles(ApiTokenScope scope) {
        return new String[] {ROLES[0], ROLES[1], scope.authority()};
    }

    /**
     * Die Kette für die Weboberfläche (Thymeleaf-Seiten).
     *
     * <p><b>CSRF (Cross-Site Request Forgery):</b> Eine fremde Webseite könnte ein
     * unsichtbares Formular enthalten, das an {@code /applications/1/delete} schickt.
     * Ist man bei uns eingeloggt, schickt der Browser das Session-Cookie mit, und die
     * Anfrage sähe echt aus. Darum muss jedes Formular zusätzlich ein geheimes Token
     * mitschicken, das nur unsere eigenen Seiten kennen. Thymeleaf fügt es bei
     * {@code th:action} automatisch ein, htmx schickt es als Header (siehe app.js).
     *
     * <p><b>Content-Security-Policy:</b> Der Browser führt nur Skripte und Styles von
     * unserem eigenen Server aus, keine eingebetteten ({@code <script>...</script>} im
     * HTML). Gelingt es jemandem, HTML in eine Seite zu schmuggeln (z. B. über eine
     * Notiz), läuft sein Skript trotzdem nicht. Darum steht bei uns alles JavaScript in
     * eigenen Dateien unter /js.
     */
    @Bean
    @Order(2)
    SecurityFilterChain webSecurityFilterChain(HttpSecurity http, FormLoginThrottling throttling) throws Exception {
        http
                // Schutz gegen Passwort-Raten: gesperrt? Dann gar nicht erst das Passwort prüfen.
                .addFilterBefore(throttling.filter(), UsernamePasswordAuthenticationFilter.class)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/register", "/error").permitAll()
                        // "Demo ausprobieren" (nur wenn eingeschaltet, sonst gibt es /demo gar nicht)
                        .requestMatchers(HttpMethod.POST, "/demo").permitAll()
                        .requestMatchers("/webjars/**", "/css/**", "/js/**", "/favicon.ico", "/favicon.svg").permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")              // eigene Seite statt der von Spring
                        .usernameParameter("email")
                        // zählen Erfolg und Fehlschlag mit (FormLoginThrottling)
                        .successHandler(throttling.successHandler("/board"))
                        .failureHandler(throttling.failureHandler()))
                .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(
                                "default-src 'self'; img-src 'self' data:; object-src 'none'; "
                                        + "base-uri 'self'; form-action 'self'; frame-ancestors 'none'"))
                        .referrerPolicy(referrer -> referrer.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN)));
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
