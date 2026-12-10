package com.evcharging.auth.account;

import java.time.Instant;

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

// TC-032
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EmailConstraintTests {

    @Autowired
    RegistrationService registrationService;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void emptyTable() {
        jdbc.update("delete from users");
    }

    @Test
    void duplicateEmailFromTheDatabaseBecomesEmailAlreadyUsed() {
        insert("eleni@example.com", "DRIVER");

        assertThatThrownBy(() -> registrationService.saveNew(account("eleni@example.com", Role.DRIVER)))
                .isInstanceOf(EmailAlreadyUsedException.class);
        assertThat(userCount()).isEqualTo(1);
    }

    @Test
    void otherConstraintIsNotTreatedAsDuplicateEmail() {
        insert("first@example.com", "SUPER_ADMIN");

        assertThatThrownBy(() -> registrationService.saveNew(account("second@example.com", Role.SUPER_ADMIN)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .isNotInstanceOf(EmailAlreadyUsedException.class)
                .hasMessageContaining("users_single_super_admin_uk");
        assertThat(userCount()).isEqualTo(1);
    }

    private void insert(String email, String role) {
        jdbc.update("insert into users (email, password_hash, display_name, role) values (?, ?, ?, ?)",
                email, "x", "Existing", role);
    }

    private static UserAccount account(String email, Role role) {
        return new UserAccount(email, "x", "New", role, Instant.parse("2026-12-10T09:00:00Z"));
    }

    private int userCount() {
        return jdbc.queryForObject("select count(*) from users", Integer.class);
    }
}
