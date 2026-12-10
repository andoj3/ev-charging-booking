package com.evcharging.auth.token;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import com.evcharging.auth.account.Role;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

@Component
public class TokenIssuer {

    private final JwtEncoder encoder;
    private final String keyId;
    private final Clock clock;
    private final String issuer;
    private final Duration lifetime;

    public TokenIssuer(SigningKey signingKey, Clock clock,
            @Value("${auth.jwt.issuer}") String issuer,
            @Value("${auth.jwt.lifetime}") Duration lifetime) {
        this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(signingKey.privateJwk())));
        this.keyId = signingKey.keyId();
        this.clock = clock;
        this.issuer = issuer;
        this.lifetime = lifetime;
    }

    public IssuedToken issue(UUID userId, Role role) {
        // iat and exp are whole seconds in a JWT, so expiresAt must be too
        Instant issuedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(lifetime);

        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).type("JWT").keyId(keyId).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId.toString())
                .claim("role", role.name())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .build();

        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, expiresAt);
    }
}
