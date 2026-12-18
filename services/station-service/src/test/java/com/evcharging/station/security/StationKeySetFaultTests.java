package com.evcharging.station.security;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.evcharging.station.TestTokens;
import com.evcharging.station.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder;
import com.github.tomakehurst.wiremock.http.Fault;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// TC-070: a fresh context per test, so each one starts with an empty key cache
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class StationKeySetFaultTests {

    private static final String UNAVAILABLE = """
            {"title":"Service Unavailable","status":503,"detail":"The service is not available."}""";

    private static final int KEY_SET_PORT = freePort();

    // not started until a test needs it, so its port starts out closed
    private static final WireMockServer keySet = new WireMockServer(wireMockConfig().port(KEY_SET_PORT));

    @Autowired
    MockMvcTester mvc;

    private final String token = TestTokens.valid();

    @DynamicPropertySource
    static void keySetUri(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWKS_URI", () -> "http://localhost:" + KEY_SET_PORT + TestTokens.KEY_SET_PATH);
    }

    @AfterEach
    void stopKeySet() {
        if (keySet.isRunning()) {
            keySet.stop();
        }
    }

    @Test
    void cachedKeyKeepsWorkingWhenTheKeySetFails() {
        startKeySet(keySetResponse());
        assertThat(status()).isEqualTo(404);

        keySet.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse().withStatus(500)));
        assertThat(status()).isEqualTo(404);

        keySet.stop();
        assertThat(status()).isEqualTo(404);
    }

    @Test
    void noKeyAndKeySetDownGives503QuicklyThenRecoversWithoutRestart() {
        long start = System.nanoTime();
        expectUnavailable(send());
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));

        startKeySet(keySetResponse());
        assertThat(status()).isEqualTo(404);
    }

    @Test
    void noKeyAndKeySetAnswers500Gives503() {
        startKeySet(aResponse().withStatus(500));
        expectUnavailable(send());
    }

    @Test
    void noKeyAndConnectionResetGives503() {
        startKeySet(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER));
        expectUnavailable(send());
    }

    @Test
    void noKeyAndKeySetTooSlowGives503AfterTheReadTimeout() {
        startKeySet(keySetResponse().withFixedDelay(8000));
        long start = System.nanoTime();

        expectUnavailable(send());

        Duration took = Duration.ofNanos(System.nanoTime() - start);
        assertThat(took).isBetween(Duration.ofMillis(1500), Duration.ofSeconds(5));
    }

    @Test
    void keySetBodyThatIsNotAKeySetGives503() {
        startKeySet(aResponse().withHeader("Content-Type", "application/json").withBody("not a key set"));
        expectUnavailable(send());
    }

    private void startKeySet(ResponseDefinitionBuilder response) {
        keySet.start();
        keySet.resetAll();
        keySet.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(response));
    }

    private static ResponseDefinitionBuilder keySetResponse() {
        return aResponse().withHeader("Content-Type", "application/json").withBody(TestTokens.keySetJson());
    }

    private MvcTestResult send() {
        return mvc.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private int status() {
        return send().getResponse().getStatus();
    }

    private static void expectUnavailable(MvcTestResult result) {
        assertThat(result).hasStatus(503);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).hasBodyTextEqualTo(UNAVAILABLE);
    }

    private static int freePort() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
