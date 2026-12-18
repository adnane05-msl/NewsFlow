package com.newsflow.security;

import com.newsflow.config.AppProperties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private AppProperties buildProps(String secret, long expMs) {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret(secret);
        props.getJwt().setExpirationMs(expMs);
        return props;
    }

    @Test
    void generateAndValidateToken() {
        JwtService jwtService = new JwtService(buildProps("super-secret-test-key-at-least-32-characters-long", 60_000L));
        String token = jwtService.generateToken("admin@newsflow.local", "ROLE_ADMIN", "Admin");

        assertTrue(jwtService.isValid(token));
        assertEquals("admin@newsflow.local", jwtService.extractEmail(token));
        assertFalse(jwtService.isValid(token + "corrupted"));
    }

    @Test
    void expiredTokenIsRejected() {
        JwtService jwtService = new JwtService(buildProps("super-secret-test-key-at-least-32-characters-long", -1_000L));
        String token = jwtService.generateToken("admin@newsflow.local", "ROLE_ADMIN", "Admin");

        assertFalse(jwtService.isValid(token));
    }

    @Test
    void shortSecretThrowsOnInit() {
        assertThrows(IllegalStateException.class, () -> new JwtService(buildProps("too-short", 60_000L)));
    }
}
