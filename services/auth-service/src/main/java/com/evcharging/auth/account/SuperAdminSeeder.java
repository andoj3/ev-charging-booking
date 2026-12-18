package com.evcharging.auth.account;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.evcharging.auth.web.InvalidField;

@Component
public class SuperAdminSeeder implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminSeeder.class);

    private static final String EMAIL_VARIABLE = "AUTH_SUPER_ADMIN_EMAIL";
    private static final String PASSWORD_VARIABLE = "AUTH_SUPER_ADMIN_PASSWORD";

    private final UserAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String email;
    private final String password;
    private final String displayName;

    public SuperAdminSeeder(UserAccountRepository accounts, PasswordEncoder passwordEncoder, Clock clock,
            @Value("${auth.super-admin.email:}") String email,
            @Value("${auth.super-admin.password:}") String password,
            @Value("${auth.super-admin.display-name:Super Admin}") String displayName) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.email = email;
        this.password = password;
        this.displayName = displayName;
    }

    // runs before the web server starts, so no request can take the email between the check and the insert
    @Override
    public void afterSingletonsInstantiated() {
        seedIfMissing();
    }

    public void seedIfMissing() {
        if (accounts.existsByRole(Role.SUPER_ADMIN)) {
            log.info("Super Admin exists; start-up settings for it are not used");
            return;
        }

        checkSettings();
        String normalisedEmail = RegisterValidator.normaliseEmail(email);
        if (accounts.existsByEmail(normalisedEmail)) {
            throw emailTaken();
        }

        var account = new UserAccount(
                normalisedEmail,
                passwordEncoder.encode(password),
                displayName,
                Role.SUPER_ADMIN,
                clock.instant());
        // no surrounding transaction: a failed insert leaves it rollback-only, so the re-check needs a new one
        try {
            UserAccount saved = accounts.saveAndFlush(account);
            log.info("Super Admin created with id {}", saved.getId());
        } catch (DataIntegrityViolationException e) {
            // another instance seeding at the same moment wins through the unique index
            if (accounts.existsByRole(Role.SUPER_ADMIN)) {
                log.info("Super Admin was created by another instance");
                return;
            }
            if (RegistrationService.violatesEmailConstraint(e)) {
                throw emailTaken();
            }
            throw e;
        }
    }

    // messages name the variable, never its value
    private void checkSettings() {
        List<InvalidField> errors = RegisterValidator.validate(new RegisterRequest(email, password, displayName));
        List<String> problems = new ArrayList<>();
        for (InvalidField error : errors) {
            problems.add(variableFor(error.field()) + ": " + error.message());
        }
        boolean passwordFailed = errors.stream().anyMatch(error -> error.field().equals("password"));
        if (!passwordFailed && password.codePoints().anyMatch(Character::isISOControl)) {
            problems.add(PASSWORD_VARIABLE + ": Password contains a control character, check the line endings of the .env file");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException(String.join("; ", problems));
        }
    }

    private static String variableFor(String field) {
        return switch (field) {
            case "email" -> EMAIL_VARIABLE;
            case "password" -> PASSWORD_VARIABLE;
            default -> "auth.super-admin.display-name";
        };
    }

    private static IllegalStateException emailTaken() {
        return new IllegalStateException(EMAIL_VARIABLE + " is already used by another account");
    }
}
