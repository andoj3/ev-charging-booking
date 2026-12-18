package com.evcharging.station.security;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.test.context.SpringBootTest;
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

// TC-068: requests straight to Station, as if the gateway were bypassed
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class StationTokenTests {

    private static final String UNAUTHORIZED = """
            {"title":"Unauthorized","status":401,"detail":"A valid token is required."}""";

    @RegisterExtension
    static WireMockExtension auth = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @LocalServerPort
    int port;

    private final HttpClient http = HttpClient.newHttpClient();

    @DynamicPropertySource
    static void keySetUri(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + TestTokens.KEY_SET_PATH);
    }

    @BeforeEach
    void publishKeySet() {
        auth.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(TestTokens.keySetJson())));
    }

    @Test
    void missingOrMalformedTokenGets401() throws Exception {
        expectUnauthorized(send("GET", "/api/stations/x"));
        for (String header : new String[] {"Bearer garbage", "Basic dXNlcjpwYXNz", "Bearer "}) {
            expectUnauthorized(send("GET", "/api/stations/x", "Authorization", header));
        }
        expectUnauthorized(send("GET", "/api/stations/x?access_token=" + TestTokens.valid()));
    }

    @Test
    void everyBadTokenGetsTheSame401() throws Exception {
        Map<String, String> bad = new LinkedHashMap<>();
        bad.put("role edited", TestTokens.roleEdited(TestTokens.valid()));
        bad.put("another key with the same kid", TestTokens.signedBy(TestTokens.newKey(TestTokens.keyId())));
        bad.put("alg none", TestTokens.algNone());
        bad.put("HS256 with the public key", TestTokens.hs256WithPublicKey());
        bad.put("iss evil", TestTokens.withClaims(c -> c.issuer("evil")));
        bad.put("expired 90 s ago", TestTokens.expiredSecondsAgo(90));
        bad.put("no exp", TestTokens.withClaims(c -> c.expirationTime(null)));
        bad.put("sub 42", TestTokens.withClaims(c -> c.subject("42")));
        bad.put("role ADMIN", TestTokens.withClaims(c -> c.claim("role", "ADMIN")));

        for (var entry : bad.entrySet()) {
            var response = send("GET", "/api/stations/x", "Authorization", "Bearer " + entry.getValue());
            assertThat(response.statusCode()).as(entry.getKey()).isEqualTo(401);
            expectUnauthorized(response);
        }
    }

    // a valid token passes the check; Station has no handler yet, so the answer is 404
    @Test
    void validTokenPassesTheCheck() throws Exception {
        assertThat(send("GET", "/api/stations/x", "Authorization", "Bearer " + TestTokens.valid()).statusCode())
                .isEqualTo(404);
        assertThat(send("GET", "/api/stations/x", "Authorization", "Bearer " + TestTokens.expiredSecondsAgo(30))
                .statusCode()).isEqualTo(404);
    }

    @Test
    void pingAndHealthWorkWithoutATokenAndIgnoreAStaleOne() throws Exception {
        String expired = "Bearer " + TestTokens.expiredSecondsAgo(3600);
        for (String path : new String[] {"/api/stations/ping", "/actuator/health"}) {
            assertThat(send("GET", path).statusCode()).as(path).isEqualTo(200);
            assertThat(send("GET", path, "Authorization", expired).statusCode()).as(path).isEqualTo(200);
            assertThat(send("GET", path, "Authorization", "Bearer garbage").statusCode()).as(path).isEqualTo(200);
        }
    }

    @Test
    void lowerCaseSchemeIsAccepted() throws Exception {
        assertThat(send("GET", "/api/stations/x", "Authorization", "bearer " + TestTokens.valid()).statusCode())
                .isEqualTo(404);
    }

    @Test
    void preflightWithoutATokenGets401() throws Exception {
        expectUnauthorized(send("OPTIONS", "/api/stations/x",
                "Origin", "http://example.com",
                "Access-Control-Request-Method", "GET"));
    }

    @Test
    void withTwoAuthorizationHeadersTheFirstDecides() throws Exception {
        String valid = "Bearer " + TestTokens.valid();

        expectUnauthorized(send("GET", "/api/stations/x", "Authorization", "Bearer garbage", "Authorization", valid));
        assertThat(send("GET", "/api/stations/x", "Authorization", valid, "Authorization", "Bearer garbage")
                .statusCode()).isEqualTo(404);
    }

    @Test
    void wrongMethodOnThePingPathNeedsAToken() throws Exception {
        expectUnauthorized(send("POST", "/api/stations/ping"));
    }

    private HttpResponse<String> send(String method, String path, String... headers) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .method(method, HttpRequest.BodyPublishers.noBody());
        for (int i = 0; i < headers.length; i += 2) {
            request.header(headers[i], headers[i + 1]);
        }
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void expectUnauthorized(HttpResponse<String> response) {
        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().allValues("WWW-Authenticate")).containsExactly("Bearer");
        assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
        assertThat(response.body()).isEqualTo(UNAUTHORIZED);
    }
}
