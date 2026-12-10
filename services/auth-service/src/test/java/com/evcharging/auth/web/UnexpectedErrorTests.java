package com.evcharging.auth.web;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.evcharging.auth.TestcontainersConfiguration;
import com.evcharging.auth.account.RegistrationService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class UnexpectedErrorTests {

    @Autowired
    MockMvcTester mvc;

    @MockitoBean
    RegistrationService registrationService;

    @Test
    void unexpectedErrorGivesAPlainProblemAndOneErrorLog(CapturedOutput output) {
        given(registrationService.register(any())).willThrow(new IllegalStateException("internal detail Zx91"));

        var result = mvc.post().uri("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"eleni@example.com\", \"password\": \"correct-horse-1\", \"displayName\": \"Eleni\"}")
                .exchange();

        assertThat(result).hasStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$").asMap().containsOnlyKeys("title", "status", "detail");
        assertThat(result).bodyJson().extractingPath("$.title").isEqualTo("Internal Server Error");
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(500);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Unexpected error.");
        assertThat(result).bodyText().doesNotContain("Zx91", "IllegalStateException", "at com.");
        assertThat(output.getOut()).contains("ERROR", "Unexpected error", "java.lang.IllegalStateException: internal detail Zx91");
    }
}
