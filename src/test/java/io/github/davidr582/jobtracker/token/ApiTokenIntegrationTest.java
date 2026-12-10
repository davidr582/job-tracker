package io.github.davidr582.jobtracker.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

import io.github.davidr582.jobtracker.FixedClockTestConfig;
import io.github.davidr582.jobtracker.TestcontainersConfiguration;
import io.github.davidr582.jobtracker.common.BadRequestException;
import io.github.davidr582.jobtracker.common.ConflictException;
import io.github.davidr582.jobtracker.common.ResourceNotFoundException;
import io.github.davidr582.jobtracker.company.CompanyService;
import io.github.davidr582.jobtracker.company.dto.CompanyRequest;
import io.github.davidr582.jobtracker.security.AppUser;
import io.github.davidr582.jobtracker.security.AppUserDetailsService;
import io.github.davidr582.jobtracker.token.ApiTokenService.CreatedToken;
import io.github.davidr582.jobtracker.user.Role;
import io.github.davidr582.jobtracker.user.UserAccount;
import io.github.davidr582.jobtracker.user.UserAccountRepository;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Persönliche API-Tokens von vorne bis hinten: auf der Webseite anlegen, damit die API
 * aufrufen, an den Scope-Grenzen abprallen, widerrufen.
 *
 * <p>Gleiche Konfiguration wie die anderen Integrationstests, damit Spring den schon
 * gestarteten Anwendungskontext wiederverwendet.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, FixedClockTestConfig.class})
class ApiTokenIntegrationTest {

    /** "Heute" in den Tests, siehe FixedClockTestConfig. */
    private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");

    @Autowired
    MockMvcTester mvc;
    @Autowired
    ApiTokenService tokens;
    @Autowired
    ApiTokenRepository repository;
    @Autowired
    UserAccountRepository users;
    @Autowired
    PasswordEncoder passwordEncoder;
    @Autowired
    AppUserDetailsService userDetailsService;
    @Autowired
    CompanyService companies;

    private AppUser me;

    @BeforeEach
    void setUp() {
        me = newUser();
    }

    // ------------------------------------------------------------------ Scopes

    @Test
    void readToken_canReadOwnData_butNotWriteOrReachOtherEndpoints() {
        companies.create(me.id(), new CompanyRequest("Lesbar GmbH", null, null, null));
        String token = create(me, ApiTokenScope.APPLICATIONS_READ);

        assertThat(get("/api/companies", token)).hasStatusOk()
                .bodyJson().extractingPath("$[*].name").asArray().containsExactly("Lesbar GmbH");
        assertThat(get("/api/applications", token)).hasStatusOk();

        // Schreiben, Kontodaten, Statistik: nur mit Passwort-Anmeldung
        assertThat(post("/api/companies", token, "{\"name\": \"Neu\"}")).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/auth/me", token)).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(get("/api/stats", token)).hasStatus(HttpStatus.FORBIDDEN);
        // und erst recht nicht in die Weboberfläche: Dort zählt nur die Session
        assertThat(mvc.get().uri("/board").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .hasStatus3xxRedirection();
    }

    @Test
    void suggestionsToken_cannotReadApplications() {
        String token = create(me, ApiTokenScope.SUGGESTIONS_WRITE);

        MvcTestResult result = get("/api/applications", token);
        assertThat(result).hasStatus(HttpStatus.FORBIDDEN).hasContentType("application/problem+json");
    }

    @Test
    void unknownExpiredAndRevokedTokens_get401() {
        assertThat(get("/api/companies", "jt_gibtEsNicht")).hasStatus(HttpStatus.UNAUTHORIZED)
                .bodyJson().extractingPath("$.detail").isEqualTo("Für diese Anfrage ist ein gültiges Token nötig.");

        // Abgelaufen: direkt in die Datenbank, weil die Uhr in Tests stillsteht
        String expired = "jt_abgelaufen-" + UUID.randomUUID();
        repository.save(new ApiToken(me.id(), "alt", ApiTokenService.hash(expired), "jt_abgel",
                EnumSet.of(ApiTokenScope.APPLICATIONS_READ), NOW.minusSeconds(7200), NOW.minusSeconds(1)));
        assertThat(get("/api/companies", expired)).hasStatus(HttpStatus.UNAUTHORIZED);

        String revoked = create(me, ApiTokenScope.APPLICATIONS_READ);
        assertThat(get("/api/companies", revoked)).hasStatusOk();
        tokens.revoke(me.id(), tokens.findAll(me.id()).getFirst().id());
        assertThat(get("/api/companies", revoked)).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void tokenSeesOnlyItsOwnersData() {
        AppUser other = newUser();
        companies.create(other.id(), new CompanyRequest("Fremd AG", null, null, null));
        String myToken = create(me, ApiTokenScope.APPLICATIONS_READ);

        assertThat(get("/api/companies", myToken)).hasStatusOk().bodyJson().extractingPath("$").asArray().isEmpty();
    }

    // ------------------------------------------------------------------ Service

    @Test
    void create_storesOnlyHash_andRemembersLastUse() {
        CreatedToken created = tokens.create(me.id(), "  Mail-Agent  ", EnumSet.of(ApiTokenScope.SUGGESTIONS_WRITE), 90);

        assertThat(created.plainText()).startsWith("jt_").hasSize(3 + 43);   // 32 Bytes Base64url = 43 Zeichen
        assertThat(created.token().name()).isEqualTo("Mail-Agent");
        assertThat(created.token().prefix()).isEqualTo(created.plainText().substring(0, 9));
        assertThat(created.token().expiresAt()).isEqualTo(NOW.plusSeconds(90L * 24 * 3600));
        assertThat(created.token().lastUsedAt()).isNull();

        ApiToken stored = repository.findById(created.token().id()).orElseThrow();
        assertThat(stored.getTokenPrefix()).doesNotContain(created.plainText().substring(9));
        assertThat(repository.findByTokenHash(ApiTokenService.hash(created.plainText()))).isPresent();

        assertThat(tokens.authenticate(created.plainText())).get()
                .extracting(auth -> auth.getPrincipal().userId()).isEqualTo(me.id());
        assertThat(tokens.findAll(me.id()).getFirst().lastUsedAt()).isEqualTo(NOW);
    }

    @Test
    void create_rejectsInvalidInputAndTooManyTokens() {
        Set<ApiTokenScope> scopes = EnumSet.of(ApiTokenScope.SUGGESTIONS_WRITE);
        assertThatThrownBy(() -> tokens.create(me.id(), " ", scopes, 90)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> tokens.create(me.id(), "x", Set.of(), 90)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> tokens.create(me.id(), "x", scopes, 9999)).isInstanceOf(BadRequestException.class);

        for (int i = 0; i < ApiTokenService.MAX_TOKENS_PER_USER; i++) {
            tokens.create(me.id(), "Token " + i, scopes, 7);
        }
        assertThatThrownBy(() -> tokens.create(me.id(), "eins zu viel", scopes, 7))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void revoke_foreignToken_isNotFound() {
        AppUser other = newUser();
        create(other, ApiTokenScope.APPLICATIONS_READ);
        Long foreignId = tokens.findAll(other.id()).getFirst().id();

        assertThatThrownBy(() -> tokens.revoke(me.id(), foreignId)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void scopes_roundTripThroughTheDatabaseColumn() {
        Set<ApiTokenScope> all = EnumSet.allOf(ApiTokenScope.class);
        assertThat(ApiTokenScope.parse(ApiTokenScope.join(all))).isEqualTo(all);
        assertThat(ApiTokenScope.parse("gibts:nicht suggestions:write")).containsExactly(ApiTokenScope.SUGGESTIONS_WRITE);
    }

    // ------------------------------------------------------------------ Webseite

    @Test
    void webPage_createShowsTokenOnce_thenListsItWithoutSecret() {
        MvcTestResult created = mvc.post().uri("/settings/tokens").with(user(me)).with(csrf())
                .param("name", "Mail-Agent").param("scopes", "SUGGESTIONS_WRITE", "APPLICATIONS_READ")
                .param("validDays", "30").exchange();
        assertThat(created).hasStatus3xxRedirection().hasRedirectedUrl("/settings/tokens");
        String plainText = (String) created.getMvcResult().getFlashMap().get("newToken");
        assertThat(plainText).startsWith("jt_");

        // Das Token funktioniert sofort ...
        assertThat(get("/api/companies", plainText)).hasStatusOk();
        // ... und die Liste zeigt nur den Anfang
        assertThat(mvc.get().uri("/settings/tokens").with(user(me))).hasStatusOk().bodyText()
                .contains("Mail-Agent", plainText.substring(0, 9) + "…", "applications:read")
                .doesNotContain(plainText);

        Long id = tokens.findAll(me.id()).getFirst().id();
        assertThat(mvc.post().uri("/settings/tokens/" + id + "/revoke").with(user(me)).with(csrf()))
                .hasStatus3xxRedirection();
        assertThat(tokens.findAll(me.id())).isEmpty();
    }

    @Test
    void webPage_invalidInputShowsError() {
        MvcTestResult result = mvc.post().uri("/settings/tokens").with(user(me)).with(csrf())
                // "_scopes" schickt der Browser bei jeder Checkbox-Gruppe mit (Thymeleaf
                // fügt das versteckte Feld ein). So erfährt Spring: "keine angehakt".
                .param("name", "Ohne Rechte").param("_scopes", "on").param("validDays", "30").exchange();
        assertThat(result).hasStatus3xxRedirection();
        assertThat(result.getMvcResult().getFlashMap().get("error")).asString().contains("Berechtigung");
        assertThat(tokens.findAll(me.id())).isEmpty();
    }

    @Test
    void api_cannotManageTokens() {
        // Es gibt bewusst keinen API-Endpunkt für Tokens; der Pfad gehört zur API-Kette
        String token = create(me, ApiTokenScope.APPLICATIONS_READ);
        assertThat(post("/api/tokens", token, "{}")).hasStatus(HttpStatus.FORBIDDEN);
    }

    // ------------------------------------------------------------------ Hilfsmethoden

    private String create(AppUser owner, ApiTokenScope... scopes) {
        return tokens.create(owner.id(), "Test", EnumSet.copyOf(Set.of(scopes)), 30).plainText();
    }

    private MvcTestResult get(String uri, String token) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private MvcTestResult post(String uri, String token, String json) {
        return mvc.post().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private AppUser newUser() {
        String email = "token-" + UUID.randomUUID() + "@example.com";
        users.save(new UserAccount(email, passwordEncoder.encode("geheim123"), Role.USER));
        return (AppUser) userDetailsService.loadUserByUsername(email);
    }
}
