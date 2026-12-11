package com.evcharging.auth.account;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CurrentAccountController {

    private final UserAccountRepository repository;

    public CurrentAccountController(UserAccountRepository repository) {
        this.repository = repository;
    }

    // a disabled account still gets 200: its token stays valid until it expires
    @GetMapping("/api/auth/me")
    public AccountResponse currentAccount(@AuthenticationPrincipal Jwt jwt) {
        return repository.findById(UUID.fromString(jwt.getSubject()))
                .map(AccountResponse::from)
                .orElseThrow(UnknownAccountException::new);
    }
}
