package com.auralife.api;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PostgresMigrationTests {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.flyway.enabled", () -> true);
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add(
            "app.security.jwt-secret-base64",
            () -> "dGVzdC1vbmx5LWtleS1tYXRlcmlhbC1mb3ItdGVzdHMtMzItYnl0ZXMh"
        );
    }

    @Test
    void migrationsRunAndCreateApplicationSchema() {
        Integer roleCount = jdbcTemplate.queryForObject("select count(*) from auralife.roles", Integer.class);
        Integer migrationCount = jdbcTemplate.queryForObject(
            "select count(*) from auralife.flyway_schema_history where success = true",
            Integer.class
        );
        assertTrue(roleCount != null && roleCount >= 3);
        assertTrue(migrationCount != null && migrationCount >= 11);
    }
}
