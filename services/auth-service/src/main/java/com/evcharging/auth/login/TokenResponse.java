package com.evcharging.auth.login;

import com.evcharging.auth.account.Role;

public record TokenResponse(String accessToken, String tokenType, String expiresAt, Role role) {

    @Override
    public String toString() {
        return "TokenResponse[accessToken=***, tokenType=" + tokenType + ", expiresAt=" + expiresAt
                + ", role=" + role + "]";
    }
}
