package com.evcharging.auth.account;

public class UnknownAccountException extends RuntimeException {

    public UnknownAccountException() {
        super("No account for the token's subject");
    }
}
