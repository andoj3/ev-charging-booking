package com.evcharging.station.security;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.evcharging.station.TestTokens;
import com.evcharging.station.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// TC-066
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "logging.level.org.springframework.security=DEBUG",
        "logging.level.com.evcharging=DEBUG"})
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class TokenLoggingTests {

    private static final String MARKER = "St4Nk9Wq6p";

    @RegisterExtension
    static WireMockExtension auth = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void keySetUri(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + TestTokens.KEY_SET_PATH);
    }

    @Test
    void noTokenOrPayloadMarkerIsLogged(CapturedOutput output) throws Exception {
        Instant now = Instant.now();
        String valid = TestTokens.withClaims(c -> c.claim("note", MARKER));
        String edited = TestTokens.roleEdited(valid);
        String expired = TestTokens.withClaims(c -> c
                .claim("note", MARKER)
                .issueTime(Date.from(now.minusSeconds(7200)))
                .expirationTime(Date.from(now.minusSeconds(3600))));

        auth.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse().withStatus(500)));
        assertThat(status(valid)).isEqualTo(503);

        auth.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(TestTokens.keySetJson())));
        assertThat(status(valid)).isEqualTo(404);
        for (String token : List.of(edited, expired, "garbage" + MARKER)) {
            assertThat(status(token)).isEqualTo(401);
        }

        String all = output.getAll();
        assertThat(all).contains("key set unavailable", "401 for /api/stations/x");
        assertThat(all)
                .doesNotContain(MARKER)
                .doesNotContain(valid, edited, expired)
                .doesNotContain(valid.split("\\.")[1], valid.split("\\.")[2])
                .doesNotContain("eyJ");
    }

    private int status(String token) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/stations/x"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
    }
}
