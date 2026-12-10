package com.evcharging.auth.account;

public record RegisterRequest(String email, String password, String displayName) {

    @Override
    public String toString() {
        return "RegisterRequest[email=" + email + ", password=***, displayName=" + displayName + "]";
    }
}
