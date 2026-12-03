package com.gharse.auth;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** Plain unit tests: no Spring context, no database. */
class JwtUtilTest {

    private static String secret() {
        return UUID.randomUUID() + UUID.randomUUID().toString();
    }

    @Test
    void refusesBlankSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtUtil(""));
    }

    @Test
    void refusesNullSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtUtil(null));
    }

    @Test
    void refusesShortSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtUtil("too-short"));
    }

    @Test
    void messageNamesTheVariableToSet() {
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> new JwtUtil(""));
        assertTrue(e.getMessage().contains("JWT_SECRET"));
    }

    @Test
    void roundTripKeepsSubjectAndRole() {
        JwtUtil jwt = new JwtUtil(secret());
        Optional<Claims> claims = jwt.parse(jwt.generate(42L, "SELLER"));
        assertTrue(claims.isPresent());
        assertEquals("42", claims.get().getSubject());
        assertEquals("SELLER", claims.get().get("role", String.class));
    }

    @Test
    void rejectsTokenSignedWithAnotherSecret() {
        String token = new JwtUtil(secret()).generate(1L, "ADMIN");
        assertTrue(new JwtUtil(secret()).parse(token).isEmpty());
    }

    @Test
    void rejectsTamperedToken() {
        JwtUtil jwt = new JwtUtil(secret());
        String token = jwt.generate(1L, "BUYER");
        assertTrue(jwt.parse(token.substring(0, token.length() - 1) + "x").isEmpty());
    }

    @Test
    void rejectsGarbage() {
        assertTrue(new JwtUtil(secret()).parse("not-a-jwt").isEmpty());
    }
}
