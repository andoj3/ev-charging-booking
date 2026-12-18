package com.evcharging.station.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.evcharging.station.TestTokens;
import com.evcharging.station.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.nimbusds.jose.jwk.RSAKey;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// a fresh context per test, so each one starts with an empty key cache
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class StationKeySetTests {

    @RegisterExtension
    static WireMockExtension auth = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @Autowired
    MockMvcTester mvc;

    private final String token = TestTokens.valid();

    @DynamicPropertySource
    static void keySetUri(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + TestTokens.KEY_SET_PATH);
    }

    @BeforeEach
    void publishKeySet() {
        publish(TestTokens.keySetJson());
    }

    // TC-069
    @Test
    void keySetIsFetchedOnceForManyRequests() {
        for (int i = 0; i < 5; i++) {
            assertThat(status(token)).isEqualTo(404);
        }

        assertThat(keySetRequests()).isEqualTo(1);
    }

    // TC-069
    @Test
    void unknownKidCausesExactlyOneFetchAndANewKeyIsPickedUp() {
        assertThat(status(token)).isEqualTo(404);
        assertThat(keySetRequests()).isEqualTo(1);

        String unknownKid = TestTokens.signedBy(TestTokens.newKey("unknown-kid"));
        for (int expected = 2; expected <= 3; expected++) {
            assertThat(status(unknownKid)).isEqualTo(401);
            assertThat(keySetRequests()).isEqualTo(expected);
        }

        RSAKey second = TestTokens.newKey("second-key");
        publish(TestTokens.keySetJson(second));
        assertThat(status(TestTokens.signedBy(second))).isEqualTo(404);
        assertThat(keySetRequests()).isEqualTo(4);

        assertThat(status(token)).isEqualTo(404);
        assertThat(keySetRequests()).isEqualTo(4);
    }

    // TC-071: an unknown kid empties the cache before the fetch, so a failed fetch leaves no key
    @Test
    void unknownKidWhileTheKeySetFailsLeavesNoKeyUntilItRecovers() {
        assertThat(status(token)).isEqualTo(404);

        auth.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse().withStatus(500)));
        assertThat(status(TestTokens.signedBy(TestTokens.newKey("unknown-kid")))).isEqualTo(503);
        assertThat(keySetRequests()).isEqualTo(2);

        assertThat(status(token)).isEqualTo(503);
        assertThat(keySetRequests()).isEqualTo(3);

        publish(TestTokens.keySetJson());
        assertThat(status(token)).isEqualTo(404);
        assertThat(keySetRequests()).isEqualTo(4);
    }

    private int status(String token) {
        return mvc.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange().getResponse().getStatus();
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
