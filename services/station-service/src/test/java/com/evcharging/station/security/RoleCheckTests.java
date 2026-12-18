package com.evcharging.station.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.evcharging.station.TestTokens;
import com.evcharging.station.TestcontainersConfiguration;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

// TC-072
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RoleCheckTests.SuperAdminOnlyController.class})
class RoleCheckTests {

    private static final String PATH = "/api/stations/test-super-admin-only";

    @RegisterExtension
    static WireMockExtension auth = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    @Autowired
    MockMvcTester mvc;

    @DynamicPropertySource
    static void keySetUri(DynamicPropertyRegistry registry) {
        registry.add("AUTH_JWKS_URI", () -> auth.baseUrl() + TestTokens.KEY_SET_PATH);
    }

    @BeforeEach
    void publishKeySet() {
        auth.stubFor(get(urlEqualTo(TestTokens.KEY_SET_PATH)).willReturn(aResponse()
                .withHeader("Content-Type", "application/json")
                .withBody(TestTokens.keySetJson())));
    }

    @Test
    void driverAndStationAdminGet403Problem() {
        for (String role : new String[] {"DRIVER", "STATION_ADMIN"}) {
            var result = call(role);

            assertThat(result).hasStatus(HttpStatus.FORBIDDEN);
            assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
            assertThat(result).bodyJson().isStrictlyEqualTo("""
                    {"title":"Forbidden","status":403,"detail":"You do not have access to this resource."}""");
        }
    }

    @Test
    void superAdminIsAllowed() {
        var result = call("SUPER_ADMIN");

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).hasBodyTextEqualTo("ok");
    }

    @Test
    void noTokenGives401BeforeTheRoleIsChecked() {
        var result = mvc.get().uri(PATH).exchange();

        assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(result).hasHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
    }

    private MvcTestResult call(String role) {
        String token = TestTokens.withClaims(c -> c.claim("role", role));
        return mvc.get().uri(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + token).exchange();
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
