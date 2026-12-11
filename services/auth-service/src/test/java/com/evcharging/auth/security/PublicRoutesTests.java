package com.evcharging.auth.security;

import java.time.Clock;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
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
import com.evcharging.auth.account.Role;
import com.evcharging.auth.token.SigningKey;
import com.evcharging.auth.token.TokenIssuer;

import static org.assertj.core.api.Assertions.assertThat;

// TC-052
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PublicRoutesTests {

    private static final String PASSWORD = "correct-horse-1";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SigningKey signingKey;

    private List<String> headers;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from users");
        var twoHoursAgo = Clock.offset(Clock.systemUTC(), Duration.ofHours(-2));
        String expired = new TokenIssuer(signingKey, twoHoursAgo, "evcharging-auth", Duration.ofMinutes(60))
                .issue(UUID.randomUUID(), Role.DRIVER).value();
        headers = Arrays.asList(null, "Bearer garbage", "Bearer " + expired);
    }

    @Test
    void registerIgnoresTheAuthorizationHeader() {
        for (int i = 0; i < headers.size(); i++) {
            var result = register("user" + i + "@example.com", headers.get(i));

            assertThat(result).hasStatus(HttpStatus.CREATED);
            assertThat(result).bodyJson().extractingPath("$").asMap()
                    .containsOnlyKeys("id", "email", "displayName", "role");
        }
    }

    @Test
    void loginIgnoresTheAuthorizationHeader() {
        assertThat(register("eleni@example.com", null)).hasStatus(HttpStatus.CREATED);

        for (String header : headers) {
            var request = mvc.post().uri("/api/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\": \"eleni@example.com\", \"password\": \"" + PASSWORD + "\"}");
            var result = (header == null ? request : request.header(HttpHeaders.AUTHORIZATION, header)).exchange();

            assertThat(result).hasStatus(HttpStatus.OK);
            assertThat(result).hasHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            assertThat(result).bodyJson().extractingPath("$.tokenType").isEqualTo("Bearer");
        }
    }

    @Test
    void pingKeySetAndHealthIgnoreTheAuthorizationHeader() throws Exception {
        String keySet = get("/.well-known/jwks.json", null).getResponse().getContentAsString();

        for (String header : headers) {
            assertThat(get("/api/auth/ping", header)).hasStatus(HttpStatus.OK);
            assertThat(get("/actuator/health", header)).hasStatus(HttpStatus.OK);
            assertThat(get("/actuator/health/db", header)).hasStatus(HttpStatus.OK);

            var keySetResult = get("/.well-known/jwks.json", header);
            assertThat(keySetResult).hasStatus(HttpStatus.OK);
            assertThat(keySetResult.getResponse().getContentAsString()).isEqualTo(keySet);
        }
    }

    @Test
    void wrongMethodOnAPublicPathNeedsAToken() {
        var result = get("/api/auth/login", null);

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    }

    private MvcTestResult register(String email, String header) {
        var request = mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\", \"password\": \"" + PASSWORD
                        + "\", \"displayName\": \"Eleni\"}");
        return (header == null ? request : request.header(HttpHeaders.AUTHORIZATION, header)).exchange();
    }

    private MvcTestResult get(String path, String header) {
        var request = mvc.get().uri(path);
        return (header == null ? request : request.header(HttpHeaders.AUTHORIZATION, header)).exchange();
    }
}
