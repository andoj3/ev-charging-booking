package com.evcharging.analytics.security;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.evcharging.analytics.TestTokens;
import com.evcharging.analytics.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.WireMockServer;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// TC-073
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ServiceTokenSmokeTests {

    private static final String PREFIX = "/api/analytics";

    private static final int KEY_SET_PORT = freePort();

    // not started until a test needs it, so its port starts out closed
    private static final WireMockServer keySet = new WireMockServer(wireMockConfig().port(KEY_SET_PORT));

    @Autowired
    MockMvcTester mvc;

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
    void missingOrForgedTokenGets401() {
        startKeySet();

        expectUnauthorized(mvc.get().uri(PREFIX + "/x").exchange());
        expectUnauthorized(call(TestTokens.signedBy(TestTokens.newKey(TestTokens.keyId()))));
    }

    // a valid token passes the check; there is no handler yet, so the answer is 404
    @Test
    void validTokenPassesTheCheck() {
        startKeySet();

        assertThat(call(TestTokens.valid())).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void pingAndHealthWorkWithoutATokenAndIgnoreAStaleOne() {
        String expired = "Bearer " + TestTokens.expiredSecondsAgo(3600);
        for (String path : new String[] {PREFIX + "/ping", "/actuator/health"}) {
            assertThat(mvc.get().uri(path).exchange()).hasStatus(HttpStatus.OK);
            assertThat(mvc.get().uri(path).header(HttpHeaders.AUTHORIZATION, expired).exchange())
                    .hasStatus(HttpStatus.OK);
        }
    }

    @Test
    @DirtiesContext(methodMode = DirtiesContext.MethodMode.BEFORE_METHOD)
    void noKeyAndKeySetUnreachableGives503() {
        var result = call(TestTokens.valid());

        assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).hasBodyTextEqualTo("""
                {"title":"Service Unavailable","status":503,"detail":"The service is not available."}""");
    }

    private MvcTestResult call(String token) {
        return mvc.get().uri(PREFIX + "/x").header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
    }

    private static void expectUnauthorized(MvcTestResult result) {
        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).hasBodyTextEqualTo("""
                {"title":"Unauthorized","status":401,"detail":"A valid token is required."}""");
    }

    private static void startKeySet() {
        keySet.start();
        keySet.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(TestTokens.keySetJson())));
    }

    private static int freePort() {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
