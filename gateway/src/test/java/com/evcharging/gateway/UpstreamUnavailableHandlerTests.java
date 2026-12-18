package com.evcharging.gateway;

import java.net.NoRouteToHostException;
import java.net.SocketException;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

class UpstreamUnavailableHandlerTests {

    private final UpstreamUnavailableHandler handler = new UpstreamUnavailableHandler();

    @Test
    void noRouteToHostGives503() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/auth/me"));
        var error = new RuntimeException("connect failed",
                new NoRouteToHostException("auth-service/172.20.0.6:8081"));

        StepVerifier.create(handler.handle(exchange, error)).verifyComplete();

        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(exchange.getResponse().getHeaders().getContentType()).isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .expectNext("""
                        {"title":"Service Unavailable","status":503,"detail":"The service is not available."}""")
                .verifyComplete();
    }

    @Test
    void connectionResetAfterTheRequestWasSentIsLeftAlone() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/auth/me"));
        var error = new SocketException("Connection reset");

        StepVerifier.create(handler.handle(exchange, error)).verifyErrorMatches(e -> e == error);

        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }
}
