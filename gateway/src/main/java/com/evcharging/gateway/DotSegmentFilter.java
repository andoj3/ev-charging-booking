package com.evcharging.gateway;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class DotSegmentFilter implements WebFilter {

    private static final Pattern ENCODED_DOT = Pattern.compile("%2e", Pattern.CASE_INSENSITIVE);
    private static final Pattern PATH_PARAMS = Pattern.compile("(;|%3b).*", Pattern.CASE_INSENSITIVE);

    private static final String BODY = """
            {"title":"Bad Request","status":400,"detail":"The path is not valid."}""";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!hasDotSegment(exchange.getRequest().getURI().getRawPath())) {
            return chain.filter(exchange);
        }
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.BAD_REQUEST);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        var buffer = response.bufferFactory().wrap(BODY.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private boolean hasDotSegment(String rawPath) {
        for (String segment : rawPath.split("/")) {
            // tomcat ignores ";params", so "..;" still means ".."
            String decoded = PATH_PARAMS.matcher(ENCODED_DOT.matcher(segment).replaceAll(".")).replaceAll("");
            if (decoded.equals(".") || decoded.equals("..")) {
                return true;
            }
        }
        return false;
    }
}
