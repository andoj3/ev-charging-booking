package com.evcharging.gateway.security;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.Duration;

import com.evcharging.gateway.TestTokens;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// a fresh context per test, so each one starts with an empty key cache
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class GatewayKeySetFaultTests {

    private static final String UNAVAILABLE = """
            {"title":"Service Unavailable","status":503,"detail":"The service is not available."}""";

    private static final int KEY_SET_PORT = freePort();

    // not started until a test needs it, so its port starts out closed
    private static final WireMockServer keySet = new WireMockServer(wireMockConfig().port(KEY_SET_PORT));

    @RegisterExtension
    static WireMockExtension station = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @Autowired
    WebTestClient client;

    private final String token = "Bearer " + TestTokens.valid();

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWKS_URI", () -> "http://localhost:" + KEY_SET_PORT + TestTokens.KEY_SET_PATH);
        registry.add("STATION_URL", station::baseUrl);
    }

    @BeforeEach
    void stubStation() {
        station.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)));
    }

    @AfterEach
    void stopKeySet() {
        if (keySet.isRunning()) {
            keySet.stop();
        }
    }

    // TC-064
    @Test
    void cachedKeyKeepsWorkingWhenTheKeySetFails() {
        startKeySet();
        expectForwarded(token);

        keySet.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        expectForwarded(token);
        station.verify(2, getRequestedFor(urlEqualTo("/api/stations/x")));
    }

    // TC-064
    @Test
    void noKeyAndKeySetDownGives503QuicklyThenRecoversWithoutRestart() {
        long start = System.nanoTime();
        expectUnavailable(token);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));

        startKeySet();
        expectForwarded(token);
    }

    // TC-064
    @Test
    void noKeyAndKeySetTooSlowGives503WithinTheTimeout() {
        keySet.start();
        keySet.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(TestTokens.keySetJson())
                .withFixedDelay(8000)));
        long start = System.nanoTime();

        client.mutate().responseTimeout(Duration.ofSeconds(15)).build()
                .get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, token)
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody(String.class).isEqualTo(UNAVAILABLE);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        station.verify(0, getRequestedFor(anyUrl()));
    }

    // TC-064
    @Test
    void unknownKidWhileTheKeySetFailsGives503AndKeepsTheCachedKey() {
        startKeySet();
        expectForwarded(token);

        keySet.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        expectUnavailable("Bearer " + TestTokens.signedBy(TestTokens.newKey("unknown-kid")));

        expectForwarded(token);
    }

    private void startKeySet() {
        keySet.start();
        keySet.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(TestTokens.keySetJson())));
    }

    private void expectForwarded(String authorization) {
        client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange().expectStatus().isOk();
    }

    private void expectUnavailable(String authorization) {
        client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, authorization)
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(String.class).isEqualTo(UNAVAILABLE);
    }

    private static int freePort() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
