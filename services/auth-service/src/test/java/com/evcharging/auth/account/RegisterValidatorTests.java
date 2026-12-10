package com.evcharging.auth.account;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.evcharging.auth.web.InvalidField;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterValidatorTests {

    private static final String EMAIL = "eleni@example.com";
    private static final String PASSWORD = "correct-horse-1";
    private static final String NAME = "Eleni P.";

    // TC-021

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t "})
    void emailMissingOrBlankIsRequired(String email) {
        assertThat(errors(email, PASSWORD, NAME)).containsExactly(error("email", "Email is required"));
    }

    @Test
    void emailIsTrimmedAndLowerCased() {
        assertThat(RegisterValidator.normaliseEmail("\t Eleni@Example.COM  ")).isEqualTo(EMAIL);
        assertThat(errors(" Eleni@Example.COM ", PASSWORD, NAME)).isEmpty();
    }

    @Test
    void emailOf254CharactersIsValid() {
        assertThat(errors(emailOfLength(254), PASSWORD, NAME)).isEmpty();
    }

    @Test
    void emailOf255CharactersIsTooLong() {
        assertThat(errors(emailOfLength(255), PASSWORD, NAME))
                .containsExactly(error("email", "Email must be at most 254 characters"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"eleni.example.com", "a@@b.gr", "@b.gr", "a@bgr"})
    void badlyFormedEmailIsNotValid(String email) {
        assertThat(errors(email, PASSWORD, NAME)).containsExactly(error("email", "Email is not valid"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a@.", "a b@c.d"})
    void basicFormatOnlyIsChecked(String email) {
        assertThat(errors(email, PASSWORD, NAME)).isEmpty();
    }

    // TC-022

    @ParameterizedTest
    @NullAndEmptySource
    void passwordMissingOrEmptyIsRequired(String password) {
        assertThat(errors(EMAIL, password, NAME)).containsExactly(error("password", "Password is required"));
    }

    @ParameterizedTest
    @ValueSource(ints = {7, 65})
    void passwordOutsideLengthLimitsIsRejected(int length) {
        assertThat(errors(EMAIL, passwordOfLength(length), NAME))
                .containsExactly(error("password", "Password must be 8 to 64 characters"));
    }

    @ParameterizedTest
    @ValueSource(ints = {8, 64})
    void passwordAtLengthLimitsIsValid(int length) {
        assertThat(errors(EMAIL, passwordOfLength(length), NAME)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"abcdefgh", "12345678", "        "})
    void passwordNeedsALetterAndADigit(String password) {
        assertThat(errors(EMAIL, password, NAME))
                .containsExactly(error("password", "Password must contain at least one letter and one digit"));
    }

    @Test
    void greekLettersCountAsLetters() {
        assertThat(errors(EMAIL, "κωδικός12", NAME)).isEmpty();
    }

    @Test
    void passwordOf72BytesIsValid() {
        assertThat(errors(EMAIL, "α".repeat(35) + "12", NAME)).isEmpty();
    }

    @Test
    void passwordOf73BytesIsTooLong() {
        assertThat(errors(EMAIL, "α".repeat(36) + "1", NAME))
                .containsExactly(error("password", "Password is too long"));
    }

    @Test
    void passwordOf64GreekCharactersIsTooLong() {
        assertThat(errors(EMAIL, "α".repeat(63) + "1", NAME))
                .containsExactly(error("password", "Password is too long"));
    }

    @Test
    void emojiCountsAsTwoCharacters() {
        String password = "😀abcdef1";

        assertThat(password).hasSize(9);
        assertThat(errors(EMAIL, password, NAME)).isEmpty();
    }

    @Test
    void passwordIsNotTrimmed() {
        assertThat(errors(EMAIL, " pass12 ", NAME)).isEmpty();
        assertThat(errors(EMAIL, "pass12", NAME))
                .containsExactly(error("password", "Password must be 8 to 64 characters"));
    }

    // TC-023

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void displayNameMissingOrBlankIsRequired(String displayName) {
        assertThat(errors(EMAIL, PASSWORD, displayName))
                .containsExactly(error("displayName", "Display name is required"));
    }

    @Test
    void displayNameIsTrimmed() {
        assertThat(RegisterValidator.normaliseDisplayName("  Eleni  ")).isEqualTo("Eleni");
    }

    @Test
    void displayNameOf50CharactersIsValid() {
        assertThat(errors(EMAIL, PASSWORD, "n".repeat(50))).isEmpty();
    }

    @Test
    void displayNameOf51CharactersIsTooLong() {
        assertThat(errors(EMAIL, PASSWORD, "n".repeat(51)))
                .containsExactly(error("displayName", "Display name must be at most 50 characters"));
    }

    @Test
    void outerSpacesDoNotCountTowardsTheLimit() {
        assertThat(errors(EMAIL, PASSWORD, " " + "n".repeat(50))).isEmpty();
    }

    // TC-024

    @Test
    void allInvalidFieldsAreReportedInOrder() {
        assertThat(errors("eleni", "short", "  ")).containsExactly(
                error("email", "Email is not valid"),
                error("password", "Password must be 8 to 64 characters"),
                error("displayName", "Display name is required"));
    }

    @Test
    void onlyTheFirstFailingRuleIsReportedPerField() {
        String longBadEmail = "a".repeat(255);

        assertThat(errors(longBadEmail, "abc", NAME)).containsExactly(
                error("email", "Email must be at most 254 characters"),
                error("password", "Password must be 8 to 64 characters"));
    }

    @Test
    void validRequestHasNoErrors() {
        assertThat(errors(EMAIL, PASSWORD, NAME)).isEmpty();
    }

    @Test
    void toStringHidesThePassword() {
        var request = new RegisterRequest(EMAIL, "secret-pass-9", NAME);

        assertThat(request.toString()).doesNotContain("secret-pass-9").contains("password=***");
    }

    private static List<InvalidField> errors(String email, String password, String displayName) {
        return RegisterValidator.validate(new RegisterRequest(email, password, displayName));
    }

    private static InvalidField error(String field, String message) {
        return new InvalidField(field, message);
    }

    private static String emailOfLength(int length) {
        String domain = "@example.com";
        return "a".repeat(length - domain.length()) + domain;
    }

    private static String passwordOfLength(int length) {
        return "a".repeat(length - 1) + "1";
    }
}
