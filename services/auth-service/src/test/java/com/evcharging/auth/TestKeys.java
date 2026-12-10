package com.evcharging.auth;

import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.util.Base64;

public final class TestKeys {

    private static final String SIGNING_KEY = generateBase64("RSA", 2048);

    private TestKeys() {
    }

    public static String signingKeyBase64() {
        return SIGNING_KEY;
    }

    public static String generateBase64(String algorithm, int bits) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(algorithm);
            generator.initialize(bits);
            return Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
