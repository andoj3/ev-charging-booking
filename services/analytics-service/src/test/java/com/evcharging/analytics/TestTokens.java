package com.evcharging.analytics;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

public final class TestTokens {

    public static final String KEY_SET_PATH = "/.well-known/jwks.json";

    private static final RSAKey KEY = newKey(null);

    private TestTokens() {
    }

    public static RSAKey newKey(String keyId) {
        try {
            var generator = new RSAKeyGenerator(2048).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256);
            return keyId == null ? generator.keyIDFromThumbprint(true).generate() : generator.keyID(keyId).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    public static String keyId() {
        return KEY.getKeyID();
    }

    public static String keySetJson(RSAKey... extraKeys) {
        Stream<RSAKey> keys = Stream.concat(Stream.of(KEY), Arrays.stream(extraKeys));
        return new JWKSet(keys.map(RSAKey::toPublicJWK).map(JWK.class::cast).toList()).toString();
    }

    public static String valid() {
        return withClaims(claims -> { });
    }

    public static String withClaims(Consumer<JWTClaimsSet.Builder> change) {
        JWTClaimsSet.Builder claims = claims();
        change.accept(claims);
        return signedBy(KEY, claims.build());
    }

    public static String expiredSecondsAgo(long seconds) {
        Instant now = Instant.now();
        return withClaims(claims -> claims
                .issueTime(Date.from(now.minusSeconds(3600 + seconds)))
                .expirationTime(Date.from(now.minusSeconds(seconds))));
    }

    public static String signedBy(RSAKey key) {
        return signedBy(key, claims().build());
    }

    public static String roleEdited(String token) {
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"DRIVER\"", "\"SUPER_ADMIN\"");
        String edited = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return parts[0] + "." + edited + "." + parts[2];
    }

    public static String algNone() {
        return new PlainJWT(claims().build()).serialize();
    }

    public static String hs256WithPublicKey() {
        try {
            byte[] secret = KEY.toRSAPublicKey().getEncoded();
            return sign(new MACSigner(secret), JWSAlgorithm.HS256, KEY.getKeyID(), claims().build());
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String signedBy(RSAKey key, JWTClaimsSet claims) {
        try {
            return sign(new RSASSASigner(key), JWSAlgorithm.RS256, key.getKeyID(), claims);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static JWTClaimsSet.Builder claims() {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer("evcharging-auth")
                .subject(UUID.randomUUID().toString())
                .claim("role", "DRIVER")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(3600)));
    }

    private static String sign(JWSSigner signer, JWSAlgorithm algorithm, String keyId, JWTClaimsSet claims)
            throws JOSEException {
        JWSHeader header = new JWSHeader.Builder(algorithm).type(JOSEObjectType.JWT).keyID(keyId).build();
        SignedJWT jwt = new SignedJWT(header, claims);
        jwt.sign(signer);
        return jwt.serialize();
    }
}
