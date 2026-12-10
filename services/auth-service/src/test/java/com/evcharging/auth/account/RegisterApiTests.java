package com.evcharging.auth.account;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.evcharging.auth.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RegisterApiTests {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void emptyTable() {
        jdbc.update("delete from users");
    }

    // TC-026
    @Test
    void validRegistrationCreatesADriver() {
        var result = register("""
                {"email": " Eleni@Example.com ", "password": "correct-horse-1", "displayName": "  Eleni P.  "}
                """);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$").asMap()
                .containsOnlyKeys("id", "email", "displayName", "role");
        assertThat(result).bodyJson().extractingPath("$.id").asString()
                .satisfies(id -> assertThat(UUID.fromString(id)).isNotNull());
        assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("eleni@example.com");
        assertThat(result).bodyJson().extractingPath("$.displayName").isEqualTo("Eleni P.");
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("DRIVER");

        Map<String, Object> row = jdbc.queryForMap("select * from users");
        assertThat(row.get("email")).isEqualTo("eleni@example.com");
        assertThat(row.get("display_name")).isEqualTo("Eleni P.");
        assertThat(row.get("role")).isEqualTo("DRIVER");
        assertThat(row.get("enabled")).isEqualTo(true);
        assertThat((String) row.get("password_hash"))
                .startsWith("{bcrypt}$2a$10$")
                .doesNotContain("correct-horse-1");
    }

    // TC-027
    @Test
    void roleEnabledAndIdInTheBodyAreIgnored() {
        var result = register("""
                {"email": "eleni@example.com", "password": "correct-horse-1", "displayName": "Eleni",
                 "role": "SUPER_ADMIN", "enabled": false, "id": "00000000-0000-0000-0000-000000000001"}
                """);

        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("DRIVER");
        assertThat(result).bodyJson().extractingPath("$.id").isNotEqualTo("00000000-0000-0000-0000-000000000001");

        Map<String, Object> row = jdbc.queryForMap("select role, enabled from users");
        assertThat(row.get("role")).isEqualTo("DRIVER");
        assertThat(row.get("enabled")).isEqualTo(true);
    }

    // TC-028
    @Test
    void sameEmailInAnotherCaseIsAConflict() {
        assertThat(register(body("eleni@example.com", "correct-horse-1", "Eleni"))).hasStatus(HttpStatus.CREATED);

        var result = register(body("Eleni@Example.com", "other-pass-2", "Other"));

        assertConflict(result);
        assertThat(userCount()).isEqualTo(1);
    }

    // TC-028
    @Test
    void emailHeldByAStationAdminIsAConflict() {
        jdbc.update("insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?)",
                "admin@example.com", "x", "Admin", "STATION_ADMIN");

        var result = register(body("ADMIN@example.com", "correct-horse-1", "Someone"));

        assertConflict(result);
        assertThat(userCount()).isEqualTo(1);
    }

    // TC-029
    @Test
    void allInvalidFieldsAreReportedAndNothingIsStored() {
        var result = register(body("eleni", "short", "  "));

        assertBadRequest(result, "One or more fields are invalid.");
        assertThat(result).bodyJson().extractingPath("$.errors").isEqualTo(List.of(
                Map.of("field", "email", "message", "Email is not valid"),
                Map.of("field", "password", "message", "Password must be 8 to 64 characters"),
                Map.of("field", "displayName", "message", "Display name is required")));
        assertThat(result).bodyText().doesNotContain("short");
        assertThat(userCount()).isZero();
    }

    // TC-029
    @Test
    void oneInvalidFieldGivesOneEntry() {
        var result = register(body("eleni@example.com", "abcdefgh", "Eleni"));

        assertBadRequest(result, "One or more fields are invalid.");
        assertThat(result).bodyJson().extractingPath("$.errors").isEqualTo(List.of(
                Map.of("field", "password", "message", "Password must contain at least one letter and one digit")));
        assertThat(result).bodyText().doesNotContain("abcdefgh");
        assertThat(userCount()).isZero();
    }

    // TC-029
    @Test
    void missingFieldsAreRequired() {
        var result = register("{}");

        assertBadRequest(result, "One or more fields are invalid.");
        assertThat(result).bodyJson().extractingPath("$.errors").isEqualTo(List.of(
                Map.of("field", "email", "message", "Email is required"),
                Map.of("field", "password", "message", "Password is required"),
                Map.of("field", "displayName", "message", "Display name is required")));
        assertThat(userCount()).isZero();
    }

    // TC-030
    @ParameterizedTest
    @ValueSource(strings = {
            "{\"email\": ",
            "",
            "[]",
            "{\"email\": {}, \"password\": \"correct-horse-1\", \"displayName\": \"Eleni\"}",
            "{\"email\": \"eleni@example.com\", \"password\": unquoted-secret-1, \"displayName\": \"Eleni\"}"})
    void unreadableBodyIsRejectedWithoutEchoingIt(String content) {
        var result = register(content);

        assertBadRequest(result, "The request body is not valid JSON.");
        assertThat(result).bodyJson().extractingPath("$.errors").asList().isEmpty();
        assertThat(result).bodyText().doesNotContain("unquoted-secret-1");
        assertThat(userCount()).isZero();
    }

    // TC-033
    @Test
    void samePasswordGivesDifferentHashes() {
        register(body("first@example.com", "same-pass-1", "First"));
        register(body("second@example.com", "same-pass-1", "Second"));

        List<String> hashes = jdbc.queryForList("select password_hash from users", String.class);
        assertThat(hashes).hasSize(2);
        assertThat(hashes).allSatisfy(hash -> assertThat(hash).isNotEqualTo("same-pass-1"));
        assertThat(hashes.get(0)).isNotEqualTo(hashes.get(1));
    }

    private MvcTestResult register(String content) {
        return mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(content)
                .exchange();
    }

    private static String body(String email, String password, String displayName) {
        return """
                {"email": "%s", "password": "%s", "displayName": "%s"}
                """.formatted(email, password, displayName);
    }

    private void assertConflict(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.CONFLICT);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Conflict");
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(409);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("An account with this email already exists");
    }

    private void assertBadRequest(MvcTestResult result, String detail) {
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Bad Request");
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(400);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(detail);
    }

    private int userCount() {
        return jdbc.queryForObject("select count(*) from users", Integer.class);
    }
}
