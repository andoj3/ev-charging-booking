package com.evcharging.auth.account;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.evcharging.auth.web.InvalidField;

public final class RegisterValidator {

    private static final Pattern EMAIL_FORMAT = Pattern.compile("^[^@]+@[^@]*\\.[^@]*$");
    private static final int EMAIL_MAX = 254;
    private static final int PASSWORD_MIN = 8;
    private static final int PASSWORD_MAX = 64;
    // bcrypt only reads the first 72 bytes
    private static final int PASSWORD_MAX_BYTES = 72;
    private static final int DISPLAY_NAME_MAX = 50;

    private RegisterValidator() {
    }

    public static String normaliseEmail(String email) {
        if (email == null) {
            return null;
        }
        return email.strip().toLowerCase(Locale.ROOT);
    }

    public static String normaliseDisplayName(String displayName) {
        if (displayName == null) {
            return null;
        }
        return displayName.strip();
    }

    public static List<InvalidField> validate(RegisterRequest request) {
        List<InvalidField> errors = new ArrayList<>();

        String emailError = checkEmail(normaliseEmail(request.email()));
        if (emailError != null) {
            errors.add(new InvalidField("email", emailError));
        }
        String passwordError = checkPassword(request.password());
        if (passwordError != null) {
            errors.add(new InvalidField("password", passwordError));
        }
        String displayNameError = checkDisplayName(normaliseDisplayName(request.displayName()));
        if (displayNameError != null) {
            errors.add(new InvalidField("displayName", displayNameError));
        }
        return errors;
    }

    private static String checkEmail(String email) {
        if (email == null || email.isEmpty()) {
            return "Email is required";
        }
        if (email.length() > EMAIL_MAX) {
            return "Email must be at most 254 characters";
        }
        if (!EMAIL_FORMAT.matcher(email).matches()) {
            return "Email is not valid";
        }
        return null;
    }

    private static String checkPassword(String password) {
        if (password == null || password.isEmpty()) {
            return "Password is required";
        }
        if (password.length() < PASSWORD_MIN || password.length() > PASSWORD_MAX) {
            return "Password must be 8 to 64 characters";
        }
        boolean hasLetter = password.codePoints().anyMatch(Character::isLetter);
        boolean hasDigit = password.codePoints().anyMatch(Character::isDigit);
        if (!hasLetter || !hasDigit) {
            return "Password must contain at least one letter and one digit";
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
            return "Password is too long";
        }
        return null;
    }

    private static String checkDisplayName(String displayName) {
        if (displayName == null || displayName.isEmpty()) {
            return "Display name is required";
        }
        if (displayName.length() > DISPLAY_NAME_MAX) {
            return "Display name must be at most 50 characters";
        }
        return null;
    }
}
