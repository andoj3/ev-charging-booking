package com.evcharging.auth.login;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.evcharging.auth.account.RegisterValidator;
import com.evcharging.auth.account.UserAccount;
import com.evcharging.auth.account.UserAccountRepository;
import com.evcharging.auth.token.IssuedToken;
import com.evcharging.auth.token.TokenIssuer;
import com.evcharging.auth.web.InvalidField;
import com.evcharging.auth.web.InvalidFieldsException;

@Service
public class LoginService {

    private static final Logger log = LoggerFactory.getLogger(LoginService.class);
    private static final int MAX_PASSWORD_BYTES = 72;
    private static final String PLACEHOLDER_PASSWORD = "placeholder-password";

    private final UserAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokenIssuer;
    private final String dummyHash;

    public LoginService(UserAccountRepository accounts, PasswordEncoder passwordEncoder, TokenIssuer tokenIssuer) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.tokenIssuer = tokenIssuer;

        long start = System.nanoTime();
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
        log.info("bcrypt cost 10: one hash took {} ms", (System.nanoTime() - start) / 1_000_000);
    }

    public TokenResponse login(LoginRequest request) {
        String email = RegisterValidator.normaliseEmail(request.email());
        String password = request.password();
        checkPresent(email, password);

        // bcrypt reads only 72 bytes, so a longer password could match on its first 72
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            passwordEncoder.matches(PLACEHOLDER_PASSWORD, dummyHash);
            throw new InvalidCredentialsException();
        }

        Optional<UserAccount> found = accounts.findByEmail(email);
        if (found.isEmpty()) {
            // same work as a wrong password, so the timing does not reveal which emails exist
            passwordEncoder.matches(password, dummyHash);
            throw new InvalidCredentialsException();
        }

        UserAccount account = found.get();
        if (!passwordEncoder.matches(password, account.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        // checked after the password, so only the owner learns the account is disabled
        if (!account.isEnabled()) {
            throw new AccountDisabledException();
        }

        IssuedToken token = tokenIssuer.issue(account.getId(), account.getRole());
        return new TokenResponse(token.value(), "Bearer", token.expiresAt().toString(), account.getRole());
    }

    private static void checkPresent(String email, String password) {
        List<InvalidField> errors = new ArrayList<>();
        if (email == null || email.isEmpty()) {
            errors.add(new InvalidField("email", "Email is required"));
        }
        if (password == null || password.isEmpty()) {
            errors.add(new InvalidField("password", "Password is required"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidFieldsException(errors);
        }
    }
}
