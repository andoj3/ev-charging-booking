package com.evcharging.auth.login;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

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
import com.nimbusds.jose.util.JSONObjectUtils;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LoginApiTests {

    private static final String PASSWORD = "correct-horse-1";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void registerEleni() {
        jdbc.update("delete from users");
        register("eleni@example.com", PASSWORD);
    }

    // TC-041
    @Test
    void correctPasswordGivesAToken() throws Exception {
        for (String email : List.of("Eleni@example.com", "  ELENI@EXAMPLE.COM  ")) {
            var result = login(email, PASSWORD);

            assertThat(result).hasStatus(HttpStatus.OK);
            assertThat(result).hasHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            assertThat(result).bodyJson().extractingPath("$").asMap()
                    .containsOnlyKeys("accessToken", "tokenType", "expiresAt", "role");
            assertThat(result).bodyJson().extractingPath("$.tokenType").isEqualTo("Bearer");
            assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("DRIVER");

            Map<String, Object> body = JSONObjectUtils.parse(result.getResponse().getContentAsString());
            Map<String, Object> claims = payload((String) body.get("accessToken"));
            long exp = ((Number) claims.get("exp")).longValue();
            assertThat(body.get("expiresAt")).isEqualTo(Instant.ofEpochSecond(exp).toString());
        }
    }

    // TC-042
    @Test
    void everyCredentialFailureGivesTheSame401() throws Exception {
        var unknownEmail = login("nobody@example.com", PASSWORD);
        var wrongPassword = login("eleni@example.com", "wrong-pass-1");
        var badEmail = login("eleni", PASSWORD);
        var longPassword = login("eleni@example.com", "a".repeat(64) + "1");

        String expected = unknownEmail.getResponse().getContentAsString();
        for (var result : List.of(unknownEmail, wrongPassword, badEmail, longPassword)) {
            assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
            assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Unauthorized");
            assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Email or password is incorrect");
            assertThat(result.getResponse().getContentAsString()).isEqualTo(expected).doesNotContain("accessToken");
        }
    }

    // TC-042
    @Test
    void noLockoutAfterTenWrongPasswords() {
        for (int i = 0; i < 10; i++) {
            assertThat(login("eleni@example.com", "wrong-pass-" + i)).hasStatus(HttpStatus.UNAUTHORIZED);
        }

        assertThat(login("eleni@example.com", PASSWORD)).hasStatus(HttpStatus.OK);
    }

    // TC-043
    @Test
    void missingFieldsGive400() {
        assertMissing("{\"password\": \"correct-horse-1\"}", List.of(error("email", "Email is required")));
        assertMissing("{\"email\": \"   \", \"password\": \"correct-horse-1\"}", List.of(error("email", "Email is required")));
        assertMissing("{\"email\": \"eleni@example.com\"}", List.of(error("password", "Password is required")));
        assertMissing("{\"email\": \"eleni@example.com\", \"password\": \"\"}", List.of(error("password", "Password is required")));
        assertMissing("{}", List.of(error("email", "Email is required"), error("password", "Password is required")));
    }

    // TC-043
    @Test
    void malformedBodyGives400WithNoErrors() {
        var result = post("{\"email\": \"eleni@example.com\", \"password\": ");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("The request body is not valid JSON.");
        assertThat(result).bodyJson().extractingPath("$.errors").asList().isEmpty();
    }

    // TC-044
    @Test
    void disabledAccountGives403OnlyWithTheRightPassword() throws Exception {
        jdbc.update("update users set enabled = false where email = 'eleni@example.com'");

        var rightPassword = login("eleni@example.com", PASSWORD);
        assertThat(rightPassword).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(rightPassword).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(rightPassword).bodyJson().extractingPath("$.title").isEqualTo("Forbidden");
        assertThat(rightPassword).bodyJson().extractingPath("$.detail")
                .isEqualTo("This account is disabled. Contact the platform operator.");
        assertThat(rightPassword).bodyText().doesNotContain("accessToken");

        var wrongPassword = login("eleni@example.com", "wrong-pass-1");
        var unknownEmail = login("nobody@example.com", PASSWORD);
        assertThat(wrongPassword).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(wrongPassword.getResponse().getContentAsString())
                .isEqualTo(unknownEmail.getResponse().getContentAsString());
    }

    // TC-046
    @Test
    void passwordOf72BytesWorksAndOneMoreCharacterDoesNot() {
        String password72Bytes = "α".repeat(35) + "12";
        register("greek@example.com", password72Bytes);

        assertThat(login("greek@example.com", password72Bytes)).hasStatus(HttpStatus.OK);
        assertThat(login("greek@example.com", password72Bytes + "x")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private void assertMissing(String content, List<Map<String, String>> errors) {
        var result = post(content);

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("One or more fields are invalid.");
        assertThat(result).bodyJson().extractingPath("$.errors").isEqualTo(errors);
        assertThat(result).bodyText().doesNotContain("accessToken");
    }

    private void register(String email, String password) {
        var result = mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\", \"displayName\": \"Test\"}".formatted(email, password))
                .exchange();
        assertThat(result).hasStatus(HttpStatus.CREATED);
    }

    private MvcTestResult login(String email, String password) {
        return post("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password));
    }

    private MvcTestResult post(String content) {
        return mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(content)
                .exchange();
    }

    private static Map<String, String> error(String field, String message) {
        return Map.of("field", field, "message", message);
    }

    private static Map<String, Object> payload(String token) throws Exception {
        String part = token.split("\\.")[1];
        return JSONObjectUtils.parse(new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8));
    }
}
