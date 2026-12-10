package com.evcharging.auth.account;

import java.time.Clock;
import java.util.List;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.evcharging.auth.web.InvalidField;
import com.evcharging.auth.web.InvalidFieldsException;

@Service
public class RegistrationService {

    private static final String EMAIL_CONSTRAINT = "users_email_uk";

    private final UserAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public RegistrationService(UserAccountRepository accounts, PasswordEncoder passwordEncoder, Clock clock) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional
    public UserAccount register(RegisterRequest request) {
        List<InvalidField> errors = RegisterValidator.validate(request);
        if (!errors.isEmpty()) {
            throw new InvalidFieldsException(errors);
        }

        String email = RegisterValidator.normaliseEmail(request.email());
        if (accounts.existsByEmail(email)) {
            throw new EmailAlreadyUsedException();
        }

        // self-registration always creates a Driver
        var account = new UserAccount(
                email,
                passwordEncoder.encode(request.password()),
                RegisterValidator.normaliseDisplayName(request.displayName()),
                Role.DRIVER,
                clock.instant());
        return saveNew(account);
    }

    // the unique constraint is the real guard when two requests pass the lookup together
    UserAccount saveNew(UserAccount account) {
        try {
            return accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            if (violatesEmailConstraint(e)) {
                throw new EmailAlreadyUsedException();
            }
            throw e;
        }
    }

    private static boolean violatesEmailConstraint(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation) {
                return EMAIL_CONSTRAINT.equalsIgnoreCase(violation.getConstraintName());
            }
        }
        return false;
    }
}
