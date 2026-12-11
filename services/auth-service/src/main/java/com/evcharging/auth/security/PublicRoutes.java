package com.evcharging.auth.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatchers;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

final class PublicRoutes {

    static final RequestMatcher MATCHER = RequestMatchers.anyOf(
            pathPattern(HttpMethod.POST, "/api/auth/register"),
            pathPattern(HttpMethod.POST, "/api/auth/login"),
            pathPattern(HttpMethod.GET, "/api/auth/ping"),
            pathPattern(HttpMethod.GET, "/.well-known/jwks.json"),
            pathPattern(HttpMethod.GET, "/actuator/health/**"),
            pathPattern(HttpMethod.GET, "/actuator/info"),
            pathPattern("/error"));

    private PublicRoutes() {
    }
}
