package com.evcharging.gateway.security;

import com.evcharging.gateway.TestTokens;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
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
class GatewayKeySetTests {

    @RegisterExtension
    static WireMockExtension auth = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();
    @RegisterExtension
    static WireMockExtension station = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @Autowired
    WebTestClient client;

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) {
        registry.add("AUTH_URL", auth::baseUrl);
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + TestTokens.KEY_SET_PATH);
        registry.add("STATION_URL", station::baseUrl);
    }

    @BeforeEach
    void stubUpstreams() {
        publish(TestTokens.keySetJson());
        station.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)));
    }

    // TC-062
    @Test
    void validTokenIsForwardedUnchangedAndTheKeySetFetchedOnce() {
        String header = "Bearer " + TestTokens.valid();

        for (int i = 0; i < 5; i++) {
            client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, header)
                    .exchange().expectStatus().isOk();
        }

        var forwarded = station.findAll(getRequestedFor(urlEqualTo("/api/stations/x")));
        assertThat(forwarded).hasSize(5);
        for (LoggedRequest request : forwarded) {
            assertThat(request.getHeaders().getHeader(HttpHeaders.AUTHORIZATION).values()).containsExactly(header);
            assertThat(request.containsHeader("X-User-Id")).isFalse();
            assertThat(request.containsHeader("X-Role")).isFalse();
        }
        assertThat(keySetRequests()).isEqualTo(1);
    }

    // TC-063
    @Test
    void unknownKidCausesExactlyOneFetchAndANewKeyIsPickedUp() {
        client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.valid())
                .exchange().expectStatus().isOk();
        assertThat(keySetRequests()).isEqualTo(1);

        String unknownKid = "Bearer " + TestTokens.signedBy(TestTokens.newKey("unknown-kid"));
        for (int expected = 2; expected <= 3; expected++) {
            client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, unknownKid)
                    .exchange().expectStatus().isUnauthorized();
            assertThat(keySetRequests()).isEqualTo(expected);
        }

        RSAKey second = TestTokens.newKey("second-key");
        publish(TestTokens.keySetJson(second));
        client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, "Bearer " + TestTokens.signedBy(second))
                .exchange().expectStatus().isOk();
        assertThat(keySetRequests()).isEqualTo(4);
    }

    private void publish(String keySet) {
        auth.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(keySet)));
    }

    private int keySetRequests() {
        return auth.findAll(getRequestedFor(urlEqualTo(TestTokens.KEY_SET_PATH))).size();
    }
}
