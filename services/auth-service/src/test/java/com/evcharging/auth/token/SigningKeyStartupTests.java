package com.evcharging.auth.token;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.evcharging.auth.AuthServiceApplication;
import com.evcharging.auth.TestKeys;
import com.evcharging.auth.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class SigningKeyStartupTests {

    private static final String GARBAGE = "not-a-key!Zr8Wm2Qp5";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:17"));

    @Test
    void startsWithAValidKey() {
        try (var context = start(TestKeys.signingKeyBase64())) {
            assertThat(context.getBean(SigningKey.class).keyId()).isNotBlank();
        }
    }

    @Test
    void refusesToStartWithoutAKey() {
        assertThatThrownBy(() -> start(""))
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AUTH_JWT_PRIVATE_KEY is not set");
    }

    @Test
    void refusesToStartWithGarbageAndDoesNotPrintIt(CapturedOutput output) {
        assertThatThrownBy(() -> start(GARBAGE))
                .rootCause()
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AUTH_JWT_PRIVATE_KEY is not valid base64");

        assertThat(output.getAll()).contains("AUTH_JWT_PRIVATE_KEY").doesNotContain(GARBAGE);
    }

    // the variable name is passed, not the property, so the mapping in application.yml is tested too
    private static ConfigurableApplicationContext start(String keyValue) {
        return new SpringApplicationBuilder(AuthServiceApplication.class).run(
                "--server.port=0",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--AUTH_JWT_PRIVATE_KEY=" + keyValue,
                "--AUTH_SUPER_ADMIN_EMAIL=" + TestcontainersConfiguration.SUPER_ADMIN_EMAIL,
                "--AUTH_SUPER_ADMIN_PASSWORD=" + TestcontainersConfiguration.SUPER_ADMIN_PASSWORD);
    }
}
