package com.evcharging.auth.security;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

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
import com.evcharging.auth.account.Role;
import com.evcharging.auth.token.BadTokens;
import com.evcharging.auth.token.SigningKey;

import static org.assertj.core.api.Assertions.assertThat;

// TC-066
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "logging.level.org.springframework.security=DEBUG",
        "logging.level.com.evcharging=DEBUG"})
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class TokenLoggingTests {

    private static final String MARKER = "Tk5Qm8Rw2z";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    SigningKey signingKey;

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void noTokenOrPayloadMarkerIsLogged(CapturedOutput output) throws Exception {
        jdbc.update("delete from users");
        UUID id = jdbc.queryForObject(
                "insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?) returning id",
                UUID.class, "eleni@example.com", "{bcrypt}not-a-real-hash", "Eleni", "DRIVER");
        BadTokens tokens = new BadTokens(signingKey);

        String valid = tokens.signedWithClaims(id, c -> c.claim("note", MARKER));
        String edited = tokens.roleEdited(valid);
        Instant now = Instant.now();
        String expired = tokens.signedWithClaims(id, c -> c
                .claim("note", MARKER)
                .issueTime(Date.from(now.minusSeconds(7200)))
                .expirationTime(Date.from(now.minusSeconds(3600))));
        String unknownAccount = tokens.signedWithClaims(UUID.randomUUID(), c -> c.claim("note", MARKER));

        assertThat(me(valid)).isEqualTo(200);
        for (String token : List.of(edited, expired, unknownAccount, "garbage" + MARKER)) {
            assertThat(me(token)).isEqualTo(401);
        }

        String all = output.getAll();
        assertThat(all).contains("401");
        assertThat(all)
                .doesNotContain(MARKER)
                .doesNotContain(valid, edited, expired, unknownAccount)
                .doesNotContain(valid.split("\\.")[1], valid.split("\\.")[2])
                .doesNotContain("eyJ");
    }

    private int me(String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/auth/me"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }
}
