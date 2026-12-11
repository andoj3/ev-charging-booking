package com.evcharging.auth.account;

import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.Map;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.evcharging.auth.TestcontainersConfiguration;
import com.evcharging.auth.token.BadTokens;
import com.evcharging.auth.token.SigningKey;
import com.nimbusds.jose.util.JSONObjectUtils;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class CurrentAccountApiTests {

    private static final String PASSWORD = "correct-horse-1";
    private static final String UNAUTHORIZED = """
            {"title":"Unauthorized","status":401,"detail":"A valid token is required."}""";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SigningKey signingKey;

    private BadTokens tokens;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from users");
        tokens = new BadTokens(signingKey);
    }

    // TC-053
    @Test
    void driverGetsTheirAccountWithATokenFromLogin() throws Exception {
        register("eleni@example.com");
        String token = login("eleni@example.com");

        var result = me("Bearer " + token);

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);
        assertThat(result).bodyJson().extractingPath("$").asMap()
                .containsOnlyKeys("id", "email", "displayName", "role");
        Map<String, Object> row = jdbc.queryForMap(
                "select id, email, display_name, role from users where email = 'eleni@example.com'");
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(row.get("id").toString());
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("eleni@example.com");
        assertThat(result).bodyJson().extractingPath("$.displayName").isEqualTo("Eleni P.");
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("DRIVER");
        assertThat(result).bodyText().doesNotContain("$2a$", "{bcrypt}", "password", "enabled");
    }

    // TC-053
    @Test
    void adminRolesComeFromTheDatabaseRow() {
        for (Role role : new Role[] {Role.STATION_ADMIN, Role.SUPER_ADMIN}) {
            UUID id = insert(role.name().toLowerCase() + "@example.com", role);

            var result = me("Bearer " + tokens.valid(id, role));

            assertThat(result).hasStatus(HttpStatus.OK);
            assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id.toString());
            assertThat(result).bodyJson().extractingPath("$.role").isEqualTo(role.name());
            assertThat(result).bodyJson().extractingPath("$").asMap()
                    .containsOnlyKeys("id", "email", "displayName", "role");
        }
    }

    // TC-054
    @Test
    void missingOrUnusableTokenGives401() {
        var noHeader = me(null);
        var basic = me("Basic dXNlcjpwYXNz");
        var empty = me("Bearer ");
        var garbage = me("Bearer garbage");
        UUID id = insert("eleni@example.com", Role.DRIVER);
        var queryOnly = mvc.get().uri("/api/auth/me?access_token=" + tokens.valid(id, Role.DRIVER)).exchange();

        for (var result : new MvcTestResult[] {noHeader, basic, empty, garbage, queryOnly}) {
            assertUnauthorized(result);
        }
    }

    // TC-055
    @Test
    void everyBadTokenGivesTheSame401() throws Exception {
        UUID id = insert("eleni@example.com", Role.DRIVER);
        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("role edited", tokens.roleEdited(tokens.valid(id, Role.DRIVER)));
        bad.put("another key", tokens.signedByAnotherKey(id));
        bad.put("alg none", tokens.algNone(id));
        bad.put("HS256 with the public key", tokens.hs256WithPublicKey(id));
        bad.put("iss evil", tokens.signedWithClaims(id, c -> c.issuer("evil")));
        bad.put("expired 90 s ago", tokens.expiredSecondsAgo(id, 90));
        bad.put("no exp", tokens.signedWithClaims(id, c -> c.expirationTime(null)));
        bad.put("sub 42", tokens.signedWithClaims(id, c -> c.subject("42")));
        bad.put("role ADMIN", tokens.signedWithClaims(id, c -> c.claim("role", "ADMIN")));

        for (var entry : bad.entrySet()) {
            var result = me("Bearer " + entry.getValue());
            assertThat(result.getResponse().getStatus()).as(entry.getKey()).isEqualTo(401);
            assertThat(result.getResponse().getContentAsString()).as(entry.getKey()).isEqualTo(UNAUTHORIZED);
            assertUnauthorized(result);
        }

        assertThat(me("Bearer " + tokens.expiredSecondsAgo(id, 30))).hasStatus(HttpStatus.OK);
    }

    // TC-056
    @Test
    void disabledAccountStillGets200AndNothingIsWritten() {
        UUID id = insert("eleni@example.com", Role.DRIVER);
        jdbc.update("update users set enabled = false where id = ?", id);
        Timestamp updatedAt = jdbc.queryForObject("select updated_at from users where id = ?", Timestamp.class, id);

        var result = me("Bearer " + tokens.valid(id, Role.DRIVER));

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.id").isEqualTo(id.toString());
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select updated_at from users where id = ?", Timestamp.class, id))
                .isEqualTo(updatedAt);
    }

    // TC-056
    @Test
    void validTokenWithoutAnAccountGives401() {
        insert("eleni@example.com", Role.DRIVER);

        var result = me("Bearer " + tokens.valid(UUID.randomUUID(), Role.DRIVER));

        assertUnauthorized(result);
        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class)).isEqualTo(1);
    }

    private void assertUnauthorized(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        assertThat(result).bodyJson().isStrictlyEqualTo(UNAUTHORIZED);
    }

    private MvcTestResult me(String authorization) {
        var request = mvc.get().uri("/api/auth/me");
        return (authorization == null ? request : request.header(HttpHeaders.AUTHORIZATION, authorization)).exchange();
    }

    private UUID insert(String email, Role role) {
        return jdbc.queryForObject(
                "insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?) returning id",
                UUID.class, email, "{bcrypt}not-a-real-hash", "Test " + role.name(), role.name());
    }

    private void register(String email) {
        var result = mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\", \"password\": \"" + PASSWORD
                        + "\", \"displayName\": \"Eleni P.\"}")
                .exchange();
        assertThat(result).hasStatus(HttpStatus.CREATED);
    }

    private String login(String email) throws Exception {
        var result = mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\", \"password\": \"" + PASSWORD + "\"}")
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        return (String) JSONObjectUtils.parse(result.getResponse().getContentAsString()).get("accessToken");
    }
}
