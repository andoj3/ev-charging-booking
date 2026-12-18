package com.evcharging.auth.account;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import com.evcharging.auth.AuthServiceApplication;
import com.evcharging.auth.TestKeys;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
@ExtendWith(OutputCaptureExtension.class)
class SuperAdminStartupTests {

    private static final String EMAIL = "admin@evcharge.gr";
    private static final String PASSWORD = "start-admin-1";

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer(DockerImageName.parse("postgres:17"));

    private JdbcTemplate jdbc;

    @BeforeEach
    void emptyDatabase() {
        var dataSource = new DriverManagerDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update("delete from users");
    }

    static Stream<Arguments> invalidSettings() {
        return Stream.of(
                Arguments.of(null, null,
                        "AUTH_SUPER_ADMIN_EMAIL: Email is required; AUTH_SUPER_ADMIN_PASSWORD: Password is required"),
                Arguments.of("   ", PASSWORD, "AUTH_SUPER_ADMIN_EMAIL: Email is required"),
                Arguments.of(EMAIL, "", "AUTH_SUPER_ADMIN_PASSWORD: Password is required"),
                Arguments.of("admin", PASSWORD, "AUTH_SUPER_ADMIN_EMAIL: Email is not valid"),
                Arguments.of(EMAIL, "replace-with-your-own",
                        "AUTH_SUPER_ADMIN_PASSWORD: Password must contain at least one letter and one digit"),
                Arguments.of(EMAIL, "Kq7wZp3", "AUTH_SUPER_ADMIN_PASSWORD: Password must be 8 to 64 characters"),
                Arguments.of(EMAIL, "α".repeat(36) + "1", "AUTH_SUPER_ADMIN_PASSWORD: Password is too long"),
                Arguments.of(EMAIL, PASSWORD + "\r", "AUTH_SUPER_ADMIN_PASSWORD: Password contains a control "
                        + "character, check the line endings of the .env file"));
    }

    @ParameterizedTest
    @MethodSource("invalidSettings")
    void refusesToStartWithInvalidSettings(String email, String password, String message, CapturedOutput output) {
        assertThatThrownBy(() -> start(email, password))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(message);

        if (password != null && !password.isEmpty()) {
            assertThat(output.getAll()).doesNotContain(password.strip());
        }
        assertThat(userCount()).isZero();
    }

    @Test
    void refusesToStartWhenTheEmailBelongsToAnotherAccount() {
        jdbc.update("insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?)",
                EMAIL, "x", "Eleni", "DRIVER");

        assertThatThrownBy(() -> start(" Admin@EVCharge.gr ", PASSWORD))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AUTH_SUPER_ADMIN_EMAIL is already used by another account");

        assertThat(jdbc.queryForObject("select role from users where email = ?", String.class, EMAIL))
                .isEqualTo("DRIVER");
        assertThat(userCount()).isEqualTo(1);
    }

    @Test
    void startsWithoutSettingsWhenASuperAdminExists() {
        jdbc.update("insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?)",
                EMAIL, "x", "Super Admin", "SUPER_ADMIN");

        try (var context = start(null, null)) {
            assertThat(context.isRunning()).isTrue();
        }
        assertThat(userCount()).isEqualTo(1);
    }

    @Test
    void seedsBeforeTheWebServerStarts(CapturedOutput output) {
        try (var context = start(EMAIL, PASSWORD)) {
            String log = output.getOut();
            int seeded = log.indexOf("Super Admin created with id");
            int serverStarted = log.indexOf("Tomcat started on port");

            assertThat(seeded).isNotNegative();
            assertThat(serverStarted).isGreaterThan(seeded);
        }
    }

    private static ConfigurableApplicationContext start(String email, String password) {
        List<String> args = new ArrayList<>(List.of(
                "--server.port=0",
                "--spring.datasource.url=" + postgres.getJdbcUrl(),
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--AUTH_JWT_PRIVATE_KEY=" + TestKeys.signingKeyBase64()));
        if (email != null) {
            args.add("--AUTH_SUPER_ADMIN_EMAIL=" + email);
        }
        if (password != null) {
            args.add("--AUTH_SUPER_ADMIN_PASSWORD=" + password);
        }
        return new SpringApplicationBuilder(AuthServiceApplication.class).run(args.toArray(String[]::new));
    }

    private int userCount() {
        return jdbc.queryForObject("select count(*) from users", Integer.class);
    }
}
