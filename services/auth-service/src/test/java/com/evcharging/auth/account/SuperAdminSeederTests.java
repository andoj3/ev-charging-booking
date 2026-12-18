package com.evcharging.auth.account;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.evcharging.auth.TestcontainersConfiguration;
import com.nimbusds.jose.util.JSONObjectUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SuperAdminSeederTests {

    private static final String PASSWORD = "start-admin-1";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    UserAccountRepository accounts;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    Clock clock;

    @BeforeEach
    void emptyTable() {
        jdbc.update("delete from users");
    }

    @Test
    void createsOneSuperAdminWhoCanLogIn() throws Exception {
        seeder(" Admin@EVCharge.gr ", PASSWORD).seedIfMissing();

        var row = jdbc.queryForMap("select * from users where role = 'SUPER_ADMIN'");
        assertThat(row.get("email")).isEqualTo("admin@evcharge.gr");
        assertThat((String) row.get("password_hash")).startsWith("{bcrypt}$2a$10$").doesNotContain(PASSWORD);
        assertThat(row.get("display_name")).isEqualTo("Super Admin");
        assertThat(row.get("enabled")).isEqualTo(true);
        assertThat(row.get("created_at")).isNotNull();
        assertThat(row.get("updated_at")).isEqualTo(row.get("created_at"));
        assertThat(userCount()).isEqualTo(1);

        var result = login("admin@evcharge.gr", PASSWORD);
        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("SUPER_ADMIN");
        Map<String, Object> body = JSONObjectUtils.parse(result.getResponse().getContentAsString());
        assertThat(payload((String) body.get("accessToken")).get("role")).isEqualTo("SUPER_ADMIN");
    }

    @Test
    void existingSuperAdminIsNeverChanged() {
        seeder("admin@evcharge.gr", PASSWORD).seedIfMissing();
        jdbc.update("insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?)",
                "driver@example.com", "x", "Driver", "DRIVER");
        var before = superAdminRow();

        for (var settings : new String[][] {
                {"other@evcharge.gr", "another-pass-2"},
                {"", ""},
                {"admin", "short"},
                {"driver@example.com", "another-pass-2"}}) {
            assertThatCode(() -> seeder(settings[0], settings[1]).seedIfMissing()).doesNotThrowAnyException();
        }

        assertThat(superAdminRow()).isEqualTo(before);
        assertThat(jdbc.queryForObject("select count(*) from users where role = 'SUPER_ADMIN'", Integer.class))
                .isEqualTo(1);
        assertThat(login("admin@evcharge.gr", PASSWORD)).hasStatus(HttpStatus.OK);
        assertThat(login("admin@evcharge.gr", "another-pass-2")).hasStatus(HttpStatus.UNAUTHORIZED);
        assertThat(login("other@evcharge.gr", "another-pass-2")).hasStatus(HttpStatus.UNAUTHORIZED);
    }

    private SuperAdminSeeder seeder(String email, String password) {
        return new SuperAdminSeeder(accounts, passwordEncoder, clock, email, password, "Super Admin");
    }

    private Map<String, Object> superAdminRow() {
        return jdbc.queryForMap(
                "select id, email, password_hash, enabled, updated_at from users where role = 'SUPER_ADMIN'");
    }

    private int userCount() {
        return jdbc.queryForObject("select count(*) from users", Integer.class);
    }

    private MvcTestResult login(String email, String password) {
        return mvc.post().uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"%s\", \"password\": \"%s\"}".formatted(email, password))
                .exchange();
    }

    private static Map<String, Object> payload(String token) throws Exception {
        String part = token.split("\\.")[1];
        return JSONObjectUtils.parse(new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8));
    }
}
