package com.gharse;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.UUID;

/**
 * Loads the whole application context. This is an integration test: it needs a reachable
 * MySQL (dev profile, DB_PASSWORD set). The JWT secret is a random throwaway value so no
 * secret has to exist in the repository.
 */
@SpringBootTest
class GharSeBackendApplicationTests {

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @Test
    void contextLoads() {
    }

}
