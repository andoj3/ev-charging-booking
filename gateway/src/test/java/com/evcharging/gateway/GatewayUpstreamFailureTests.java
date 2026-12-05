package com.evcharging.gateway;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayUpstreamFailureTests {

    @RegisterExtension
    static WireMockExtension slowStation = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort()).build();

    @Autowired
    WebTestClient client;

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) throws IOException {
        int closedPort;
        try (var socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        registry.add("BOOKING_URL", () -> "http://localhost:" + closedPort);
        registry.add("STATION_URL", slowStation::baseUrl);
    }

    // TC-019
    @Test
    void upstreamThatIsDownAnswers503Quickly() {
        long start = System.nanoTime();

        client.get().uri("/api/bookings/ping").exchange()
                .expectStatus().isEqualTo(503)
                .expectBody().jsonPath("$.status").isEqualTo(503);

        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
    }

    // TC-020
    @Test
    void upstreamThatAnswersTooSlowlyGets503AfterResponseTimeout() {
        slowStation.stubFor(get(urlEqualTo("/api/stations/ping"))
                .willReturn(aResponse().withStatus(200).withFixedDelay(8000)));
        long start = System.nanoTime();

        client.mutate().responseTimeout(Duration.ofSeconds(15)).build()
                .get().uri("/api/stations/ping").exchange()
                .expectStatus().isEqualTo(503);

        assertThat(Duration.ofNanos(System.nanoTime() - start))
                .isBetween(Duration.ofSeconds(4), Duration.ofSeconds(7));
    }
}
