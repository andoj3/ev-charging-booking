package com.evcharging.auth.account;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.evcharging.auth.TestcontainersConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// TC-025
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UsersTableTests {

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void emptyTable() {
        jdbc.update("delete from users");
    }

    @Test
    void validRowGetsDefaults() {
        insert("eleni@example.com", "Eleni", "DRIVER");

        var row = jdbc.queryForMap("select id, enabled, created_at from users where email = 'eleni@example.com'");
        assertThat(row.get("id")).isNotNull();
        assertThat(row.get("enabled")).isEqualTo(true);
        assertThat(row.get("created_at")).isNotNull();
    }

    @Test
    void duplicateEmailFailsOnUniqueConstraint() {
        insert("eleni@example.com", "Eleni", "DRIVER");

        assertThatThrownBy(() -> insert("eleni@example.com", "Other", "STATION_ADMIN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_email_uk");
    }

    @Test
    void unknownRoleFailsOnRoleCheck() {
        assertThatThrownBy(() -> insert("eleni@example.com", "Eleni", "ADMIN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_role_ck");
    }

    @Test
    void blankDisplayNameFailsOnDisplayNameCheck() {
        assertThatThrownBy(() -> insert("eleni@example.com", "  ", "DRIVER"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_display_name_ck");
    }

    @Test
    void secondSuperAdminFailsOnPartialIndex() {
        insert("first@example.com", "First", "SUPER_ADMIN");

        assertThatThrownBy(() -> insert("second@example.com", "Second", "SUPER_ADMIN"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("users_single_super_admin_uk");
    }

    @Test
    void manyStationAdminsAreAllowed() {
        insert("a@example.com", "A", "STATION_ADMIN");
        insert("b@example.com", "B", "STATION_ADMIN");

        assertThat(jdbc.queryForObject("select count(*) from users", Integer.class)).isEqualTo(2);
    }

    private void insert(String email, String displayName, String role) {
        jdbc.update("insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?)",
                email, "x", displayName, role);
    }
}
