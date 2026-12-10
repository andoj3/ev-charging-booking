package com.evcharging.auth.account;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.evcharging.auth.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

// TC-034
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "logging.level.org.springframework.web=DEBUG",
        "logging.level.com.evcharging=DEBUG"})
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class RegisterLoggingTests {

    private static final String VALID_MARKER = "Vh4Lp8Wq2x";
    private static final String SHORT_MARKER = "Qx7Zk9";
    private static final String CONFLICT_MARKER = "Cn5Fj3Ty8w";
    private static final String UNQUOTED_MARKER = "Mj3Rt6Np1s";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void emptyTable() {
        jdbc.update("delete from users");
    }

    @Test
    void passwordsNeverReachTheLog(CapturedOutput output) throws Exception {
        assertThat(register("""
                {"email": "eleni@example.com", "password": "%s", "displayName": "Eleni"}
                """.formatted(VALID_MARKER))).isEqualTo(201);
        assertThat(register("""
                {"email": "other@example.com", "password": "%s", "displayName": "Other"}
                """.formatted(SHORT_MARKER))).isEqualTo(400);
        assertThat(register("""
                {"email": "ELENI@example.com", "password": "%s", "displayName": "Again"}
                """.formatted(CONFLICT_MARKER))).isEqualTo(409);
        assertThat(register("""
                {"email": "third@example.com", "password": %s, "displayName": "Third"}
                """.formatted(UNQUOTED_MARKER))).isEqualTo(400);

        assertThat(output.getOut()).contains("RegisterRequest[", "password=***");
        assertThat(output.getAll())
                .doesNotContain(VALID_MARKER)
                .doesNotContain(SHORT_MARKER)
                .doesNotContain(CONFLICT_MARKER)
                .doesNotContain(UNQUOTED_MARKER);
    }

    @Test
    void requestToStringHidesThePassword() {
        var request = new RegisterRequest("eleni@example.com", VALID_MARKER, "Eleni");

        assertThat(request.toString()).doesNotContain(VALID_MARKER).contains("password=***");
    }

    private int register(String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/register"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
