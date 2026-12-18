package com.evcharging.analytics.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

class ProblemEntryPoint implements AuthenticationEntryPoint {

    private static final Logger log = LoggerFactory.getLogger(ProblemEntryPoint.class);

    private static final String UNAUTHORIZED = """
            {"title":"Unauthorized","status":401,"detail":"A valid token is required."}""";

    private static final String UNAVAILABLE = """
            {"title":"Service Unavailable","status":503,"detail":"The service is not available."}""";

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException e) throws IOException {
        // the decoder could not get a key, so the token itself may be fine
        if (e instanceof AuthenticationServiceException) {
            log.warn("503 for {}: key set unavailable", request.getRequestURI());
            write(response, HttpStatus.SERVICE_UNAVAILABLE, UNAVAILABLE);
            return;
        }
        log.debug("401 for {}: {}", request.getRequestURI(), e.getMessage());
        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        write(response, HttpStatus.UNAUTHORIZED, UNAUTHORIZED);
    }

    static void write(HttpServletResponse response, HttpStatus status, String body) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
    }
}
