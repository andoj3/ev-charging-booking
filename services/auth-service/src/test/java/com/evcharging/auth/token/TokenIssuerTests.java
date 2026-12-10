package com.evcharging.auth.token;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.evcharging.auth.TestKeys;
import com.evcharging.auth.account.Role;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.util.JSONObjectUtils;
import com.nimbusds.jwt.SignedJWT;

import static org.assertj.core.api.Assertions.assertThat;

class TokenIssuerTests {

    private static final String KEY = TestKeys.signingKeyBase64();
    private static final Clock FIXED = Clock.fixed(Instant.parse("2026-12-15T09:00:00.789Z"), ZoneOffset.UTC);
    private static final UUID USER = UUID.fromString("3f6c2a8e-6b1d-4c1e-9a57-0d2f4b8e7c11");

    // TC-037
    @Test
    void headerHasExactlyAlgTypAndKid() throws Exception {
        var signingKey = new SigningKey(KEY);
        var token = issuer(signingKey).issue(USER, Role.DRIVER);

        Map<String, Object> header = decodePart(token.value(), 0);
        assertThat(header).containsOnlyKeys("alg", "typ", "kid");
        assertThat(header.get("alg")).isEqualTo("RS256");
        assertThat(header.get("typ")).isEqualTo("JWT");
        assertThat(header.get("kid")).isEqualTo(signingKey.keyId());
    }

    // TC-037
    @Test
    void claimsAreExactlyIssSubRoleIatExp() throws Exception {
        var token = issuer(new SigningKey(KEY)).issue(USER, Role.DRIVER);

        Map<String, Object> claims = decodePart(token.value(), 1);
        assertThat(claims).containsOnlyKeys("iss", "sub", "role", "iat", "exp");
        assertThat(claims.get("iss")).isEqualTo("evcharging-auth");
        assertThat(claims.get("sub")).isEqualTo(USER.toString());
        assertThat(claims.get("role")).isEqualTo("DRIVER");
        assertThat(((Number) claims.get("iat")).longValue()).isEqualTo(1797325200L);
        assertThat(((Number) claims.get("exp")).longValue()).isEqualTo(1797328800L);
    }

    // TC-037
    @Test
    void expiresAtIsOneHourAfterTheWholeSecond() {
        var token = issuer(new SigningKey(KEY)).issue(USER, Role.DRIVER);

        assertThat(token.expiresAt()).isEqualTo(Instant.parse("2026-12-15T10:00:00Z"));
        assertThat(token.expiresAt().toString()).isEqualTo("2026-12-15T10:00:00Z");
        assertThat(token.toString()).doesNotContain(token.value());
    }

    // TC-047
    @Test
    void tokenStillVerifiesAfterARestartWithTheSameKey() throws Exception {
        var beforeRestart = new SigningKey(KEY);
        var afterRestart = new SigningKey(KEY);
        var token = issuer(beforeRestart).issue(USER, Role.DRIVER);

        SignedJWT jwt = SignedJWT.parse(token.value());
        RSAKey published = (RSAKey) afterRestart.publicJwkSet().getKeyByKeyId(jwt.getHeader().getKeyID());

        assertThat(published).isNotNull();
        assertThat(published.getKeyID()).isEqualTo(beforeRestart.keyId());
        assertThat(published.getModulus()).isEqualTo(beforeRestart.publicJwk().getModulus());
        assertThat(jwt.verify(new RSASSAVerifier(published))).isTrue();
    }

    private static TokenIssuer issuer(SigningKey signingKey) {
        return new TokenIssuer(signingKey, FIXED, "evcharging-auth", Duration.ofMinutes(60));
    }

    private static Map<String, Object> decodePart(String token, int index) throws Exception {
        String part = token.split("\\.")[index];
        return JSONObjectUtils.parse(new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8));
    }
}
