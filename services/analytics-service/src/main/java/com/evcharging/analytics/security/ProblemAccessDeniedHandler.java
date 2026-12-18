package com.evcharging.analytics.security;

import java.io.IOException;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private static final String FORBIDDEN = """
            {"title":"Forbidden","status":403,"detail":"You do not have access to this resource."}""";

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException e) throws IOException {
        ProblemEntryPoint.write(response, HttpStatus.FORBIDDEN, FORBIDDEN);
    }
}
