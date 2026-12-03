package com.evcharging.analytics.ping;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.evcharging.analytics.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

// TC-002
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class PingControllerTests {

    @Autowired
    MockMvcTester mvc;

    @Test
    void pingReturnsServiceNameVersionAndTime() {
        var result = mvc.get().uri("/api/analytics/ping").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.service").isEqualTo("analytics");
        assertThat(result).bodyJson().extractingPath("$.version").isEqualTo("0.1.0");
        assertThat(result).bodyJson().extractingPath("$.time")
                .asString()
                .satisfies(time -> assertThat(Instant.parse(time)).isNotNull());
    }
}
