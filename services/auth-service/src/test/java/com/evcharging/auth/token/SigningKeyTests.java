package com.evcharging.auth.token;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.evcharging.auth.TestKeys;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyType;
import com.nimbusds.jose.jwk.KeyUse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// TC-035
class SigningKeyTests {

    private static final String KEY = TestKeys.signingKeyBase64();

    @Test
    void validKeyGivesAPublicSigningKey() {
        var signingKey = new SigningKey(KEY);
        var publicJwk = signingKey.publicJwk();

        assertThat(publicJwk.getKeyType()).isEqualTo(KeyType.RSA);
        assertThat(publicJwk.getKeyUse()).isEqualTo(KeyUse.SIGNATURE);
        assertThat(publicJwk.getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(publicJwk.isPrivate()).isFalse();
        assertThat(publicJwk.getModulus().decodeToBigInteger().bitLength()).isEqualTo(2048);
        assertThat(publicJwk.getPublicExponent().toString()).isEqualTo("AQAB");
    }

    @Test
    void privateKeyMatchesThePublicKey() {
        var signingKey = new SigningKey(KEY);

        assertThat(signingKey.privateJwk().isPrivate()).isTrue();
        assertThat(signingKey.privateJwk().getKeyID()).isEqualTo(signingKey.keyId());
        assertThat(signingKey.privateJwk().getModulus()).isEqualTo(signingKey.publicJwk().getModulus());
    }

    @Test
    void keyIdIsTheThumbprintOfThePublicKey() throws Exception {
        var publicJwk = new SigningKey(KEY).publicJwk();
        String json = "{\"e\":\"" + base64Url(publicJwk.getPublicExponent().decodeToBigInteger())
                + "\",\"kty\":\"RSA\",\"n\":\"" + base64Url(publicJwk.getModulus().decodeToBigInteger()) + "\"}";
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));

        assertThat(publicJwk.getKeyID()).isEqualTo(Base64.getUrlEncoder().withoutPadding().encodeToString(digest));
    }

    @Test
    void sameValueGivesTheSameKeyId() {
        var first = new SigningKey(KEY);
        var second = new SigningKey(KEY);

        assertThat(second.keyId()).isEqualTo(first.keyId());
        assertThat(second.publicJwk().getModulus()).isEqualTo(first.publicJwk().getModulus());
    }

    @Test
    void lineBreaksInTheValueAreIgnored() {
        String wrapped = String.join("\r\n", KEY.split("(?<=\\G.{64})")) + "\r\n";

        assertThat(new SigningKey(wrapped).keyId()).isEqualTo(new SigningKey(KEY).keyId());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\r\n"})
    void missingValueIsRefused(String value) {
        assertThatThrownBy(() -> new SigningKey(value))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("AUTH_JWT_PRIVATE_KEY is not set");
    }

    @Test
    void garbageIsRefused() {
        assertRefused("not-a-key!Zr8Wm2Qp5", "AUTH_JWT_PRIVATE_KEY is not valid base64");
    }

    @Test
    void base64ThatIsNotAKeyIsRefused() {
        String value = Base64.getEncoder().encodeToString("hello Zr8Wm2Qp5".getBytes(StandardCharsets.UTF_8));

        assertRefused(value, "AUTH_JWT_PRIVATE_KEY is not an RSA private key in PKCS#8 format");
    }

    @Test
    void ecKeyIsRefused() {
        assertRefused(TestKeys.generateBase64("EC", 256),
                "AUTH_JWT_PRIVATE_KEY is not an RSA private key in PKCS#8 format");
    }

    @Test
    void shortRsaKeyIsRefused() {
        assertRefused(TestKeys.generateBase64("RSA", 1024),
                "AUTH_JWT_PRIVATE_KEY must be an RSA key of at least 2048 bits");
    }

    private static void assertRefused(String value, String message) {
        assertThatThrownBy(() -> new SigningKey(value))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage(message)
                .hasNoCause()
                .message().doesNotContain(value);
    }

    private static String base64Url(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes[0] == 0) {
            bytes = Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
