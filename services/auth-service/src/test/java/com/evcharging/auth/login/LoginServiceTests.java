package com.evcharging.auth.login;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.evcharging.auth.TestKeys;
import com.evcharging.auth.account.Role;
import com.evcharging.auth.account.UserAccount;
import com.evcharging.auth.account.UserAccountRepository;
import com.evcharging.auth.token.SigningKey;
import com.evcharging.auth.token.TokenIssuer;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// TC-045
class LoginServiceTests {

    private static final PasswordEncoder REAL_ENCODER = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private static final String DUMMY_HASH = REAL_ENCODER.encode("dummy-value-1");
    private static final String STORED_HASH = REAL_ENCODER.encode("correct-horse-1");

    private PasswordEncoder encoder;
    private UserAccountRepository accounts;
    private LoginService loginService;

    @BeforeEach
    void setUp() {
        encoder = spy(REAL_ENCODER);
        doReturn(DUMMY_HASH).when(encoder).encode(anyString());
        accounts = mock(UserAccountRepository.class);
        var tokenIssuer = new TokenIssuer(new SigningKey(TestKeys.signingKeyBase64()), Clock.systemUTC(),
                "evcharging-auth", Duration.ofMinutes(60));
        loginService = new LoginService(accounts, encoder, tokenIssuer);
    }

    @Test
    void unknownEmailChecksTheDummyHashOnce() {
        when(accounts.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> loginService.login(new LoginRequest("nobody@example.com", "correct-horse-1")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(encoder, times(1)).matches(any(), any());
        verify(encoder).matches("correct-horse-1", DUMMY_HASH);
        verify(encoder, times(1)).encode(any());
    }

    @Test
    void wrongPasswordChecksTheStoredHashOnce() {
        when(accounts.findByEmail("eleni@example.com")).thenReturn(Optional.of(account()));

        assertThatThrownBy(() -> loginService.login(new LoginRequest("eleni@example.com", "wrong-pass-1")))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(encoder, times(1)).matches(any(), any());
        verify(encoder).matches("wrong-pass-1", STORED_HASH);
    }

    @Test
    void passwordOver72BytesChecksTheDummyHashOnceAndSkipsTheLookup() {
        String tooLong = "α".repeat(36) + "1";

        assertThatThrownBy(() -> loginService.login(new LoginRequest("eleni@example.com", tooLong)))
                .isInstanceOf(InvalidCredentialsException.class);

        verify(encoder, times(1)).matches(any(), any());
        verify(encoder).matches(anyString(), eq(DUMMY_HASH));
        verify(encoder, never()).matches(any(), eq(STORED_HASH));
        verify(accounts, never()).findByEmail(any());
    }

    private static UserAccount account() {
        return new UserAccount("eleni@example.com", STORED_HASH, "Eleni", Role.DRIVER, Instant.now());
    }
}
