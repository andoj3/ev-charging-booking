package com.evcharging.auth.token;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;
import java.util.function.Consumer;

import com.evcharging.auth.account.Role;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;

public final class BadTokens {

    private static final String ISSUER = "evcharging-auth";
    private static final Duration LIFETIME = Duration.ofMinutes(60);

    private final SigningKey signingKey;

    public BadTokens(SigningKey signingKey) {
        this.signingKey = signingKey;
    }

    public String valid(UUID user, Role role) {
        return new TokenIssuer(signingKey, Clock.systemUTC(), ISSUER, LIFETIME).issue(user, role).value();
    }

    public String expiredSecondsAgo(UUID user, long seconds) {
        Clock past = Clock.offset(Clock.systemUTC(), LIFETIME.plusSeconds(seconds).negated());
        return new TokenIssuer(signingKey, past, ISSUER, LIFETIME).issue(user, Role.DRIVER).value();
    }

    public String signedWithClaims(UUID user, Consumer<JWTClaimsSet.Builder> change) {
        JWTClaimsSet.Builder claims = claims(user);
        change.accept(claims);
        try {
            return sign(new RSASSASigner(signingKey.privateJwk()), JWSAlgorithm.RS256, claims.build());
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    public String roleEdited(String token) {
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"DRIVER\"", "\"SUPER_ADMIN\"");
        String edited = Base64.getUrlEncoder().withoutPadding().encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        return parts[0] + "." + edited + "." + parts[2];
    }

    public String signedByAnotherKey(UUID user) {
        try {
            RSAKey other = new RSAKeyGenerator(2048).keyID(signingKey.keyId()).generate();
            return sign(new RSASSASigner(other), JWSAlgorithm.RS256, claims(user).build());
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    public String algNone(UUID user) {
        return new PlainJWT(claims(user).build()).serialize();
    }

    public String hs256WithPublicKey(UUID user) {
        try {
            byte[] secret = signingKey.publicJwk().toRSAPublicKey().getEncoded();
            return sign(new MACSigner(secret), JWSAlgorithm.HS256, claims(user).build());
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private JWTClaimsSet.Builder claims(UUID user) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(user.toString())
                .claim("role", Role.DRIVER.name())
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plus(LIFETIME)));
    }

    private String sign(JWSSigner signer, JWSAlgorithm algorithm, JWTClaimsSet claims) {
        JWSHeader header = new JWSHeader.Builder(algorithm)
                .type(JOSEObjectType.JWT)
                .keyID(signingKey.keyId())
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }
}
