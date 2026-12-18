package com.evcharging.analytics.security;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;

public final class TokenRules {

    private static final Set<String> ROLES = Set.of("DRIVER", "STATION_ADMIN", "SUPER_ADMIN");

    private TokenRules() {
    }

    public static OAuth2TokenValidator<Jwt> validator(String issuer, Duration clockSkew) {
        JwtTimestampValidator timestamps = new JwtTimestampValidator(clockSkew);
        // Spring accepts a token without exp by default
        timestamps.setAllowEmptyExpiryClaim(false);

        return new DelegatingOAuth2TokenValidator<>(
                JwtTypeValidator.jwt(),
                timestamps,
                new JwtIssuerValidator(issuer),
                new JwtClaimValidator<Object>("iat", Objects::nonNull),
                new JwtClaimValidator<Object>("sub", TokenRules::isUuid),
                new JwtClaimValidator<Object>("role", ROLES::contains));
    }

    private static boolean isUuid(Object value) {
        if (!(value instanceof String text)) {
            return false;
        }
        try {
            // fromString alone also accepts short forms such as 1-2-3-4-5
            return UUID.fromString(text).toString().equals(text);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
