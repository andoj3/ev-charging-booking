package com.evcharging.auth.token;

import java.math.BigInteger;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import com.evcharging.auth.TestcontainersConfiguration;
import com.nimbusds.jose.util.JSONObjectUtils;

import static org.assertj.core.api.Assertions.assertThat;

// TC-038
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class JwksApiTests {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    SigningKey signingKey;

    @Test
    void keySetHasOnePublicRsaKeyAndNeedsNoToken() throws Exception {
        var result = mvc.get().uri("/.well-known/jwks.json").exchange();

        assertThat(result).hasStatus(HttpStatus.OK);
        assertThat(result).hasContentTypeCompatibleWith(MediaType.APPLICATION_JSON);

        Map<String, Object> body = JSONObjectUtils.parse(result.getResponse().getContentAsString());
        assertThat(body).containsOnlyKeys("keys");
        List<Object> keys = JSONObjectUtils.getJSONArray(body, "keys");
        assertThat(keys).hasSize(1);

        @SuppressWarnings("unchecked")
        Map<String, Object> key = (Map<String, Object>) keys.get(0);
        assertThat(key).containsOnlyKeys("kty", "use", "alg", "kid", "n", "e");
        assertThat(key).doesNotContainKeys("d", "p", "q", "dp", "dq", "qi");
        assertThat(key.get("kty")).isEqualTo("RSA");
        assertThat(key.get("use")).isEqualTo("sig");
        assertThat(key.get("alg")).isEqualTo("RS256");
        assertThat(key.get("kid")).isEqualTo(signingKey.keyId());
        assertThat(key.get("e")).isEqualTo("AQAB");
        BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode((String) key.get("n")));
        assertThat(modulus.bitLength()).isEqualTo(2048);
    }
}
