package com.evcharging.auth.account;

import java.util.UUID;

public record AccountResponse(UUID id, String email, String displayName, Role role) {

    static AccountResponse from(UserAccount account) {
        return new AccountResponse(account.getId(), account.getEmail(), account.getDisplayName(), account.getRole());
    }
}
