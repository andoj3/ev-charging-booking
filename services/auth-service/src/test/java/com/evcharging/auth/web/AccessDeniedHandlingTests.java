package com.evcharging.auth.web;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.evcharging.auth.TestcontainersConfiguration;
import com.evcharging.auth.account.Role;
import com.evcharging.auth.token.TokenIssuer;

import static org.assertj.core.api.Assertions.assertThat;

// TC-058
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, AccessDeniedHandlingTests.SuperAdminOnlyController.class})
class AccessDeniedHandlingTests {

    private static final String PATH = "/api/auth/test-super-admin-only";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    TokenIssuer tokenIssuer;

    @Test
    void driverTokenGives403Problem() {
        var result = mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, bearer(Role.DRIVER)).exchange();

        assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().isStrictlyEqualTo("""
                {"title":"Forbidden","status":403,"detail":"You do not have access to this resource."}""");
    }

    @Test
    void superAdminTokenIsAllowed() {
        var result = mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, bearer(Role.SUPER_ADMIN)).exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).hasBodyTextEqualTo("ok");
    }

    @Test
    void noTokenGives401BeforeTheRoleIsChecked() {
        var result = mvc.get().uri(PATH).exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().isStrictlyEqualTo("""
                {"title":"Unauthorized","status":401,"detail":"A valid token is required."}""");
    }

    private String bearer(Role role) {
        return "Bearer " + tokenIssuer.issue(UUID.randomUUID(), role).value();
    }

    @RestController
    public static class SuperAdminOnlyController {

        @PreAuthorize("hasRole('SUPER_ADMIN')")
        @GetMapping(PATH)
        public String superAdminOnly() {
            return "ok";
        }
    }
}
