package com.evcharging.gateway;

import java.net.URI;
import java.util.List;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayRoutingTests {

    @RegisterExtension
    static WireMockExtension auth = upstream();
    @RegisterExtension
    static WireMockExtension station = upstream();
    @RegisterExtension
    static WireMockExtension booking = upstream();
    @RegisterExtension
    static WireMockExtension analytics = upstream();
    @RegisterExtension
    static WireMockExtension web = upstream();

    @LocalServerPort
    int port;

    @Autowired
    WebTestClient client;

    static WireMockExtension upstream() {
        return WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();
    }

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) {
        registry.add("AUTH_URL", auth::baseUrl);
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + "/.well-known/jwks.json");
        registry.add("STATION_URL", station::baseUrl);
        registry.add("BOOKING_URL", booking::baseUrl);
        registry.add("ANALYTICS_URL", analytics::baseUrl);
        registry.add("WEB_URL", web::baseUrl);
    }

    @BeforeEach
    void resetUpstreams() {
        for (var upstream : allUpstreams()) {
            upstream.resetAll();
        }
        auth.stubFor(get(urlEqualTo("/.well-known/jwks.json"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody(TestTokens.keySetJson())));
    }

    // TC-006
    @Test
    void authPingIsForwardedWithUpstreamBody() {
        auth.stubFor(get(urlEqualTo("/api/auth/ping"))
                .willReturn(aResponse()
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"service\":\"auth\"}")));

        client.get().uri("/api/auth/ping").exchange()
                .expectStatus().isOk()
                .expectBody().json("{\"service\":\"auth\"}");

        auth.verify(1, getRequestedFor(urlEqualTo("/api/auth/ping")));
    }

    // TC-007
    @Test
    void eachPrefixGoesToItsOwnUpstream() {
        assertRoutedTo(auth, "/api/auth/ping");
        assertRoutedTo(station, "/api/stations/ping");
        assertRoutedTo(station, "/api/connectors/1", TestTokens.valid());
        assertRoutedTo(booking, "/api/bookings/ping");
        assertRoutedTo(booking, "/api/availability", TestTokens.valid());
        assertRoutedTo(analytics, "/api/analytics/ping");
        assertRoutedTo(web, "/status");
    }

    // TC-008
    @Test
    void internalPathsReturn404AndReachNoUpstream() {
        client.get().uri("/internal/connectors/1/bookability").exchange()
                .expectStatus().isNotFound();

        for (var upstream : allUpstreams()) {
            assertThat(upstream.getAllServeEvents()).isEmpty();
        }
    }

    // TC-020
    @Test
    void pathsWithDotSegmentsAreRejectedBeforeAnyUpstreamCall() {
        for (var path : List.of(
                "/api/stations/../../internal/connectors/1/bookability",
                "/api/stations/%2e%2e/%2e%2e/internal/x",
                "/api/stations/.%2e/internal/x",
                "/api/stations/..;/..;/internal/x",
                "/api/stations/..;a=b/internal/x",
                "/api/stations/%2E/ping")) {
            client.get().uri(URI.create("http://localhost:" + port + path)).exchange()
                    .expectStatus().isBadRequest();
        }

        for (var upstream : allUpstreams()) {
            assertThat(upstream.getAllServeEvents()).isEmpty();
        }
    }

    private void assertRoutedTo(WireMockExtension expected, String path) {
        assertRoutedTo(expected, path, null);
    }

    private void assertRoutedTo(WireMockExtension expected, String path, String token) {
        expected.stubFor(get(urlEqualTo(path)).willReturn(aResponse().withStatus(200)));

        var request = client.get().uri(path);
        if (token != null) {
            request = request.header("Authorization", "Bearer " + token);
        }
        request.exchange().expectStatus().isOk();

        expected.verify(1, getRequestedFor(urlEqualTo(path)));
        for (var other : allUpstreams()) {
            if (other != expected) {
                other.verify(0, getRequestedFor(urlEqualTo(path)));
            }
        }
    }

    private static List<WireMockExtension> allUpstreams() {
        return List.of(auth, station, booking, analytics, web);
    }
}
