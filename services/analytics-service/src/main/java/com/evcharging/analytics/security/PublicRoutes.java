package com.evcharging.analytics.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatchers;

import static org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern;

final class PublicRoutes {

    static final RequestMatcher MATCHER = RequestMatchers.anyOf(
            pathPattern(HttpMethod.GET, "/api/analytics/ping"),
            pathPattern(HttpMethod.GET, "/actuator/health/**"),
            pathPattern(HttpMethod.GET, "/actuator/info"),
            pathPattern("/error"));

    private PublicRoutes() {
    }
}
