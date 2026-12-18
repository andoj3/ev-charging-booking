package com.evcharging.gateway;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

@Component
@Order(-2)
public class UpstreamUnavailableHandler implements WebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(UpstreamUnavailableHandler.class);

    private static final String BODY = """
            {"title":"Service Unavailable","status":503,"detail":"The service is not available."}""";

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (!isUpstreamDown(error) || exchange.getResponse().isCommitted()) {
            return Mono.error(error);
        }
        String reason = isKeySetUnavailable(error) ? "key set unavailable" : rootCause(error).getClass().getSimpleName();
        log.warn("503 for {}: {}", exchange.getRequest().getPath(), reason);
        var response = exchange.getResponse();
        response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        DataBuffer buffer = response.bufferFactory().wrap(BODY.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    private boolean isUpstreamDown(Throwable error) {
        if (isKeySetUnavailable(error)) {
            return true;
        }
        for (Throwable t = error; t != null; t = t.getCause()) {
            // only failures before the request reached the service; a reset mid-request stays a 500
            if (t instanceof ConnectException || t instanceof NoRouteToHostException
                    || t instanceof UnknownHostException) {
                return true;
            }
            if (t instanceof ResponseStatusException e
                    && e.getStatusCode().isSameCodeAs(HttpStatus.GATEWAY_TIMEOUT)) {
                return true;
            }
        }
        return false;
    }

    private boolean isKeySetUnavailable(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof AuthenticationServiceException) {
                return true;
            }
        }
        return false;
    }

    private Throwable rootCause(Throwable error) {
        Throwable t = error;
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t;
    }
}
