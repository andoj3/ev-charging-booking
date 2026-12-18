package com.evcharging.auth.account;

import java.time.Clock;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.evcharging.auth.AuthServiceApplication;
import com.evcharging.auth.TestKeys;
import com.evcharging.auth.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "logging.level.org.springframework=DEBUG",
        "logging.level.com.evcharging=DEBUG"})
@Import(TestcontainersConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class SeedLoggingTests {

    private static final String VALID_MARKER = "Rw5Hn2Kd8v";
    private static final String INVALID_MARKER = "NoDigitMarkerPq";

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    UserAccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    Clock clock;

    @Autowired
    PostgreSQLContainer postgres;

    @BeforeEach
    void emptyTable() {
        jdbc.update("delete from users");
    }

    @Test
    void seedingLogsTheIdButNeverThePasswordOrHash(CapturedOutput output) {
        new SuperAdminSeeder(accounts, passwordEncoder, clock, "admin@evcharge.gr", VALID_MARKER, "Super Admin")
                .seedIfMissing();

        var row = jdbc.queryForMap("select id, password_hash from users where role = 'SUPER_ADMIN'");
        String hash = (String) row.get("password_hash");
        assertThat(output.getOut()).containsOnlyOnce("Super Admin created with id " + row.get("id"));
        assertThat(output.getAll()).doesNotContain(VALID_MARKER).doesNotContain(hash);
    }

    @Test
    void refusedStartNeverPrintsThePassword(CapturedOutput output) {
        assertThatThrownBy(() -> new SpringApplicationBuilder(AuthServiceApplication.class).run(
                "--server.port=0",
                "--logging.level.org.springframework=DEBUG",
                "--logging.level.com.evcharging=DEBUG",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--AUTH_JWT_PRIVATE_KEY=" + TestKeys.signingKeyBase64(),
                "--AUTH_SUPER_ADMIN_EMAIL=admin@evcharge.gr",
                "--AUTH_SUPER_ADMIN_PASSWORD=" + INVALID_MARKER))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AUTH_SUPER_ADMIN_PASSWORD");

        assertThat(output.getAll()).contains("AUTH_SUPER_ADMIN_PASSWORD").doesNotContain(INVALID_MARKER);
    }
}
