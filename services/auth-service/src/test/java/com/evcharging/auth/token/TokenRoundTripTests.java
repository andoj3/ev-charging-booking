package com.evcharging.auth.token;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import com.evcharging.auth.TestKeys;
import com.evcharging.auth.TestcontainersConfiguration;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.SignedJWT;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TokenRoundTripTests {

    private static final String PASSWORD = "correct-horse-1";

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient http = HttpClient.newHttpClient();

    @BeforeEach
    void emptyTable() {
        jdbc.update("delete from users");
    }

    // TC-039
    @Test
    void loginTokenVerifiesAgainstThePublishedKeySet() throws Exception {
        String userId = register();
        String token = login();

        SignedJWT jwt = SignedJWT.parse(token);
        RSAKey published = publishedKey(jwt.getHeader().getKeyID());
        assertThat(published).isNotNull();
        assertThat(jwt.verify(new RSASSAVerifier(published))).isTrue();

        Jwt decoded = decoder().decode(token);
        assertThat(decoded.getSubject()).isEqualTo(userId);
        assertThat(decoded.getClaimAsString("role")).isEqualTo("DRIVER");
        assertThat(decoded.getClaimAsString("iss")).isEqualTo("evcharging-auth");
        assertThat(Duration.between(decoded.getIssuedAt(), decoded.getExpiresAt())).isEqualTo(Duration.ofHours(1));
    }

    // TC-040
    @Test
    void tokenSignedByAnotherKeyIsRejected() throws Exception {
        register();
        SignedJWT real = SignedJWT.parse(login());
        String kid = real.getHeader().getKeyID();

        RSAKey foreignKey = new SigningKey(TestKeys.generateBase64("RSA", 2048)).privateJwk();
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256).type(JOSEObjectType.JWT).keyID(kid).build();
        SignedJWT forged = new SignedJWT(header, real.getJWTClaimsSet());
        forged.sign(new RSASSASigner(foreignKey));
        String forgedToken = forged.serialize();

        assertThat(SignedJWT.parse(forgedToken).verify(new RSASSAVerifier(publishedKey(kid)))).isFalse();
        assertThatThrownBy(() -> decoder().decode(forgedToken))
                .isInstanceOf(BadJwtException.class)
                .hasMessageContaining("Invalid signature");
    }

    // TC-040
    @Test
    void editedPayloadIsRejected() throws Exception {
        register();
        String[] parts = login().split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        assertThat(payload).contains("\"role\":\"DRIVER\"");

        String edited = payload.replace("\"role\":\"DRIVER\"", "\"role\":\"SUPER_ADMIN\"");
        String tampered = parts[0] + "."
                + Base64.getUrlEncoder().withoutPadding().encodeToString(edited.getBytes(StandardCharsets.UTF_8))
                + "." + parts[2];

        SignedJWT jwt = SignedJWT.parse(tampered);
        assertThat(jwt.verify(new RSASSAVerifier(publishedKey(jwt.getHeader().getKeyID())))).isFalse();
        assertThatThrownBy(() -> decoder().decode(tampered))
                .isInstanceOf(BadJwtException.class)
                .hasMessageContaining("Invalid signature");
    }

    private JwtDecoder decoder() {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(url("/.well-known/jwks.json")).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("evcharging-auth"));
        return decoder;
    }

    private RSAKey publishedKey(String kid) throws Exception {
        HttpResponse<String> response = http.send(HttpRequest.newBuilder(URI.create(url("/.well-known/jwks.json"))).build(),
                HttpResponse.BodyHandlers.ofString());
        return (RSAKey) JWKSet.parse(response.body()).getKeyByKeyId(kid);
    }

    private String register() throws Exception {
        var response = post("/api/auth/register",
                "{\"email\": \"eleni@example.com\", \"password\": \"%s\", \"displayName\": \"Eleni\"}".formatted(PASSWORD));
        assertThat(response.statusCode()).isEqualTo(201);
        return (String) JSONObjectUtils.parse(response.body()).get("id");
    }

    private String login() throws Exception {
        var response = post("/api/auth/login",
                "{\"email\": \"eleni@example.com\", \"password\": \"%s\"}".formatted(PASSWORD));
        assertThat(response.statusCode()).isEqualTo(200);
        return (String) JSONObjectUtils.parse(response.body()).get("accessToken");
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url(path)))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
