package com.evcharging.gateway.security;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.evcharging.gateway.TestTokens;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
class GatewayTokenTests {

    private static final String UNAUTHORIZED = """
            {"title":"Unauthorized","status":401,"detail":"A valid token is required."}""";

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

    @Autowired
    WebTestClient client;

    static WireMockExtension upstream() {
        return WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();
    }

    @DynamicPropertySource
    static void upstreamUrls(DynamicPropertyRegistry registry) {
        registry.add("AUTH_URL", auth::baseUrl);
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + TestTokens.KEY_SET_PATH);
        registry.add("STATION_URL", station::baseUrl);
        registry.add("BOOKING_URL", booking::baseUrl);
        registry.add("ANALYTICS_URL", analytics::baseUrl);
        registry.add("WEB_URL", web::baseUrl);
    }

    @BeforeEach
    void stubUpstreams() {
        for (var upstream : allUpstreams()) {
            upstream.stubFor(any(anyUrl()).willReturn(aResponse().withStatus(200)));
        }
        auth.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(TestTokens.keySetJson())));
    }

    // TC-059
    @Test
    void publicRoutesWorkWithoutATokenAndIgnoreAStaleOne() {
        String expired = "Bearer " + TestTokens.expiredSecondsAgo(3600);

        for (String header : new String[] {null, expired}) {
            assertThat(send(HttpMethod.POST, "/api/auth/register", header)).isEqualTo(200);
            assertThat(send(HttpMethod.POST, "/api/auth/login", header)).isEqualTo(200);
            for (String ping : List.of("/api/auth/ping", "/api/stations/ping", "/api/bookings/ping",
                    "/api/analytics/ping")) {
                assertThat(send(HttpMethod.GET, ping, header)).as(ping).isEqualTo(200);
            }
            assertThat(send(HttpMethod.GET, "/status", header)).isEqualTo(200);
            assertThat(send(HttpMethod.GET, "/", header)).isEqualTo(200);
            assertThat(send(HttpMethod.GET, "/actuator/health", header)).isEqualTo(200);
        }

        auth.verify(2, postRequestedFor(urlEqualTo("/api/auth/register")));
        auth.verify(2, postRequestedFor(urlEqualTo("/api/auth/login")));
        station.verify(2, getRequestedFor(urlEqualTo("/api/stations/ping")));
        web.verify(2, getRequestedFor(urlEqualTo("/status")));
    }

    // TC-060
    @Test
    void protectedRoutesWithoutAValidTokenGet401AndReachNoService() {
        List<String> paths = List.of("/api/auth/me", "/api/stations", "/api/connectors/1", "/api/availability",
                "/api/bookings/x", "/api/analytics/x", "/api/connectors/ping", "/api/auth/login");

        for (String header : new String[] {null, "Bearer garbage"}) {
            for (String path : paths) {
                expectUnauthorized(HttpMethod.GET, path, header);
            }
        }

        assertNoServiceCalled();
    }

    // TC-061
    @Test
    void everyBadTokenGetsTheSame401() {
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
            expectUnauthorized(HttpMethod.GET, "/api/stations/x", "Bearer " + entry.getValue());
        }
        assertNoServiceCalled();

        String control = "Bearer " + TestTokens.expiredSecondsAgo(30);
        assertThat(send(HttpMethod.GET, "/api/stations/x", control)).isEqualTo(200);
        station.verify(1, getRequestedFor(urlEqualTo("/api/stations/x")));
    }

    // TC-065
    @Test
    void wellKnownPathsGive404AndReachNoUpstream() {
        for (String path : List.of("/.well-known/jwks.json", "/.well-known/openid-configuration")) {
            for (String header : new String[] {null, "Bearer " + TestTokens.valid()}) {
                assertThat(send(HttpMethod.GET, path, header)).as(path).isEqualTo(404);
            }
        }

        assertThat(auth.getAllServeEvents()).isEmpty();
        assertThat(web.getAllServeEvents()).isEmpty();
    }

    @Test
    void withTwoAuthorizationHeadersTheFirstDecides() {
        String valid = "Bearer " + TestTokens.valid();

        client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, "Bearer garbage", valid)
                .exchange().expectStatus().isUnauthorized();
        assertNoServiceCalled();

        client.get().uri("/api/stations/x").header(HttpHeaders.AUTHORIZATION, valid, "Bearer garbage")
                .exchange().expectStatus().isOk();
        station.verify(1, getRequestedFor(urlEqualTo("/api/stations/x")));
    }

    private int send(HttpMethod method, String path, String authorization) {
        var request = client.method(method).uri(path);
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return request.exchange().returnResult(Void.class).getStatus().value();
    }

    private void expectUnauthorized(HttpMethod method, String path, String authorization) {
        var request = client.method(method).uri(path);
        if (authorization != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        request.exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().valueEquals(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .expectHeader().contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .expectBody(String.class).isEqualTo(UNAUTHORIZED);
    }

    private void assertNoServiceCalled() {
        for (var upstream : allUpstreams()) {
            assertThat(upstream.getAllServeEvents())
                    .allMatch(event -> event.getRequest().getUrl().equals(TestTokens.KEY_SET_PATH));
        }
    }

    private static List<WireMockExtension> allUpstreams() {
        return List.of(auth, station, booking, analytics, web);
    }
}
