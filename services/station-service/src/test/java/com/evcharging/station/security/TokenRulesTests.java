package com.evcharging.station.security;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

// TC-057
class TokenRulesTests {

    private static final String SUB = "3f6c2a8e-6b1d-4c1e-9a57-0d2f4b8e7c11";

    private final OAuth2TokenValidator<Jwt> rules = TokenRules.validator("evcharging-auth", Duration.ofSeconds(60));

    @Test
    void tokenAsAuthIssuesItIsAccepted() {
        assertThat(rules.validate(token(b -> { })).hasErrors()).isFalse();
    }

    @Test
    void expiredThirtySecondsAgoIsStillAccepted() {
        Instant now = Instant.now();
        var jwt = token(b -> b.issuedAt(now.minusSeconds(3630)).expiresAt(now.minusSeconds(30)));

        assertThat(rules.validate(jwt).hasErrors()).isFalse();
    }

    @Test
    void extraClaimIsIgnored() {
        assertThat(rules.validate(token(b -> b.claim("foo", "bar"))).hasErrors()).isFalse();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("badTokens")
    void badTokenIsRejected(String name, Consumer<Jwt.Builder> change) {
        assertThat(rules.validate(token(change)).hasErrors()).isTrue();
    }

    static Stream<Arguments> badTokens() {
        Instant now = Instant.now();
        return Stream.of(
                arguments("expired 90 s ago", change(b -> b.issuedAt(now.minusSeconds(3690)).expiresAt(now.minusSeconds(90)))),
                arguments("no exp", change(b -> b.claims(c -> c.remove("exp")))),
                arguments("no iat", change(b -> b.claims(c -> c.remove("iat")))),
                arguments("wrong iss", change(b -> b.issuer("evil"))),
                arguments("no iss", change(b -> b.claims(c -> c.remove("iss")))),
                arguments("typ is not JWT", change(b -> b.header("typ", "at+jwt"))),
                arguments("no sub", change(b -> b.claims(c -> c.remove("sub")))),
                arguments("sub not a UUID", change(b -> b.subject("42"))),
                arguments("sub a short UUID form", change(b -> b.subject("1-2-3-4-5"))),
                arguments("no role", change(b -> b.claims(c -> c.remove("role")))),
                arguments("role ADMIN", change(b -> b.claim("role", "ADMIN"))),
                arguments("role lower case", change(b -> b.claim("role", "driver"))),
                arguments("role a list", change(b -> b.claim("role", List.of("DRIVER")))));
    }

    @Test
    void roleBecomesOneRoleAuthorityAndSubIsTheName() {
        var authentication = new SecurityConfig().jwtAuthenticationConverter().convert(token(b -> { }));

        assertThat(authentication.getName()).isEqualTo(SUB);
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .filteredOn(name -> name.startsWith("ROLE_"))
                .containsExactly("ROLE_DRIVER");
        // Spring Security 7 always adds this one for bearer tokens
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_DRIVER", "FACTOR_BEARER");
    }

    private static Consumer<Jwt.Builder> change(Consumer<Jwt.Builder> change) {
        return change;
    }

    private static Jwt token(Consumer<Jwt.Builder> change) {
        Instant now = Instant.now();
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .header("typ", "JWT")
                .issuer("evcharging-auth")
                .subject(SUB)
                .claim("role", "DRIVER")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(3600));
        change.accept(builder);
        return builder.build();
    }
}
