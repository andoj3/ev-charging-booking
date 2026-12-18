package com.evcharging.auth.login;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.evcharging.auth.AuthServiceApplication;
import com.evcharging.auth.TestKeys;
import com.evcharging.auth.TestcontainersConfiguration;
import com.nimbusds.jose.util.JSONObjectUtils;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class LoginLoggingTests {

    private static final String PASSWORD_MARKER = "Pw7Kd2Lx9q";
    private static final String WRONG_MARKER = "Wr4Hn8Zt3m";
    private static final String UNQUOTED_MARKER = "Uq6Bc1Vs5j";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:17"));

    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void startUpAndLoginsLogNoPasswordTokenOrKey(CapturedOutput output) throws Exception {
        String key = TestKeys.signingKeyBase64();
        String token;

        try (ConfigurableApplicationContext context = start(key)) {
            int port = context.getEnvironment().getRequiredProperty("local.server.port", Integer.class);

            assertThat(post(port, "/api/auth/register", """
                    {"email": "eleni@example.com", "password": "%s", "displayName": "Eleni"}
                    """.formatted(PASSWORD_MARKER)).statusCode()).isEqualTo(201);

            HttpResponse<String> success = post(port, "/api/auth/login", """
                    {"email": "eleni@example.com", "password": "%s"}
                    """.formatted(PASSWORD_MARKER));
            assertThat(success.statusCode()).isEqualTo(200);
            token = (String) JSONObjectUtils.parse(success.body()).get("accessToken");

            assertThat(post(port, "/api/auth/login", """
                    {"email": "eleni@example.com", "password": "%s"}
                    """.formatted(WRONG_MARKER)).statusCode()).isEqualTo(401);
            assertThat(post(port, "/api/auth/login", """
                    {"email": "nobody@example.com", "password": "%s"}
                    """.formatted(WRONG_MARKER)).statusCode()).isEqualTo(401);
            assertThat(post(port, "/api/auth/login", """
                    {"email": "eleni@example.com", "password": %s}
                    """.formatted(UNQUOTED_MARKER)).statusCode()).isEqualTo(400);
        }

        String all = output.getAll();
        assertThat(all).contains("LoginRequest[", "password=***", "TokenResponse[accessToken=***");
        assertThat(all)
                .doesNotContain(PASSWORD_MARKER, WRONG_MARKER, UNQUOTED_MARKER)
                .doesNotContain(token)
                .doesNotContain("eyJ")
                .doesNotContain(key)
                .doesNotContain(key.substring(0, 40))
                .doesNotContainPattern("[A-Za-z0-9+/]{200,}");
    }

    private static ConfigurableApplicationContext start(String key) {
        return new SpringApplicationBuilder(AuthServiceApplication.class).run(
                "--server.port=0",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--logging.level.org.springframework.web=DEBUG",
                "--logging.level.com.evcharging=DEBUG",
                "--AUTH_JWT_PRIVATE_KEY=" + key,
                "--AUTH_SUPER_ADMIN_EMAIL=" + TestcontainersConfiguration.SUPER_ADMIN_EMAIL,
                "--AUTH_SUPER_ADMIN_PASSWORD=" + TestcontainersConfiguration.SUPER_ADMIN_PASSWORD);
    }

    private HttpResponse<String> post(int port, String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
