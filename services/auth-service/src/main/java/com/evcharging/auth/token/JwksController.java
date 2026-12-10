package com.evcharging.auth.token;

import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class JwksController {

    private final SigningKey signingKey;

    public JwksController(SigningKey signingKey) {
        this.signingKey = signingKey;
    }

    @GetMapping(value = "/.well-known/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> keySet() {
        return signingKey.publicJwkSet().toJSONObject();
    }
}
