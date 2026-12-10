package com.evcharging.auth.login;

public class AccountDisabledException extends RuntimeException {

    public AccountDisabledException() {
        super("This account is disabled. Contact the platform operator.");
    }
}
