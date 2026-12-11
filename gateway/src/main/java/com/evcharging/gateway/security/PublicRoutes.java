package com.evcharging.gateway.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.server.util.matcher.NegatedServerWebExchangeMatcher;
import org.springframework.security.web.server.util.matcher.OrServerWebExchangeMatcher;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatcher;

import static org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers.pathMatchers;

final class PublicRoutes {

    // web files, the gateway's own actuator and the blocked /internal and /.well-known paths are all outside /api
    static final ServerWebExchangeMatcher MATCHER = new OrServerWebExchangeMatcher(
            pathMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login"),
            pathMatchers(HttpMethod.GET, "/api/auth/ping", "/api/stations/ping", "/api/bookings/ping",
                    "/api/analytics/ping"),
            new NegatedServerWebExchangeMatcher(pathMatchers("/api/**")));

    private PublicRoutes() {
    }
}
