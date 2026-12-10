package com.evcharging.auth.web;

import java.util.List;

public class InvalidFieldsException extends RuntimeException {

    private final List<InvalidField> errors;

    public InvalidFieldsException(List<InvalidField> errors) {
        super("One or more fields are invalid.");
        this.errors = List.copyOf(errors);
    }

    public List<InvalidField> getErrors() {
        return errors;
    }
}
