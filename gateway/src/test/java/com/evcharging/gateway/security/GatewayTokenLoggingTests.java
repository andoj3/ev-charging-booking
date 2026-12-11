package com.evcharging.gateway.security;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import com.evcharging.gateway.TestTokens;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// TC-066
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "logging.level.org.springframework.security=DEBUG",
        "logging.level.com.evcharging=DEBUG"})
@AutoConfigureWebTestClient
@ExtendWith(OutputCaptureExtension.class)
class GatewayTokenLoggingTests {

    private static final String MARKER = "Gw3Lp7Xc5v";

    @RegisterExtension
    static WireMockExtension auth = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();
    @RegisterExtension
    static WireMockExtension station = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @Autowired
    WebTestClient client;

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + TestTokens.KEY_SET_PATH);
        registry.add("STATION_URL", station::baseUrl);
    }

    @Test
    void noTokenOrPayloadMarkerIsLogged(CapturedOutput output) {
        station.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)));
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
        assertThat(status(valid)).isEqualTo(200);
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

    private int status(String token) {
        return client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange().returnResult(Void.class).getStatus().value();
    }
}
