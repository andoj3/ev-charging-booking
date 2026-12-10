package com.evcharging.auth.token;

import java.security.KeyFactory;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;

@Component
public class SigningKey {

    private static final String VARIABLE = "AUTH_JWT_PRIVATE_KEY";
    private static final int MIN_BITS = 2048;

    private final RSAKey publicJwk;
    private final RSAKey privateJwk;

    public SigningKey(@Value("${auth.jwt.private-key:}") String encodedKey) {
        RSAPrivateCrtKey privateKey = parse(encodedKey);
        RSAPublicKey publicKey = derivePublicKey(privateKey);
        try {
            this.publicJwk = new RSAKey.Builder(publicKey)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyIDFromThumbprint()
                    .build();
        } catch (JOSEException e) {
            throw fail("could not be turned into a key ID");
        }
        this.privateJwk = new RSAKey.Builder(publicJwk).privateKey(privateKey).build();
    }

    public String keyId() {
        return publicJwk.getKeyID();
    }

    public RSAKey publicJwk() {
        return publicJwk;
    }

    public RSAKey privateJwk() {
        return privateJwk;
    }

    public JWKSet publicJwkSet() {
        return new JWKSet(publicJwk);
    }

    // causes are not chained: their messages can quote part of the value
    private static RSAPrivateCrtKey parse(String encodedKey) {
        if (encodedKey == null || encodedKey.isBlank()) {
            throw fail("is not set");
        }
        byte[] der;
        try {
            der = Base64.getDecoder().decode(encodedKey.replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw fail("is not valid base64");
        }
        PrivateKey key;
        try {
            key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (InvalidKeySpecException e) {
            throw fail("is not an RSA private key in PKCS#8 format");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA is not available in this JVM");
        }
        if (!(key instanceof RSAPrivateCrtKey crtKey)) {
            throw fail("is an RSA key without the values needed to derive the public key");
        }
        if (crtKey.getModulus().bitLength() < MIN_BITS) {
            throw fail("must be an RSA key of at least 2048 bits");
        }
        return crtKey;
    }

    private static RSAPublicKey derivePublicKey(RSAPrivateCrtKey privateKey) {
        try {
            var spec = new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent());
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(spec);
        } catch (NoSuchAlgorithmException | InvalidKeySpecException e) {
            throw fail("could not be used to derive the public key");
        }
    }

    private static IllegalStateException fail(String problem) {
        return new IllegalStateException(VARIABLE + " " + problem);
    }
}
