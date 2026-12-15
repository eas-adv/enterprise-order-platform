package com.easadv.enterpriseorderplatform.persistence;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers
class FlywayPostgreSQLIntegrationTest {

    private static final String POSTGRES_IMAGE = "postgres:19.0-alpine3.25";

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(POSTGRES_IMAGE)
                    .withDatabaseName("enterprise_order_platform")
                    .withUsername("eop_test")
                    .withPassword("eop_test_password");

    @Test
    void shouldCreateAllEightModuleSchemasOnPostgreSQL19() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(
                        POSTGRES.getJdbcUrl(),
                        POSTGRES.getUsername(),
                        POSTGRES.getPassword()
                )
                .locations("classpath:db/migration")
                .load();

        var migrationResult = flyway.migrate();

        assertEquals(1, migrationResult.migrationsExecuted,
                "Exactly one initial migration must execute");

        String schemaOwnershipQuery = """
                SELECT COUNT(*)
                FROM pg_namespace
                WHERE nspname IN (
                    'identity',
                    'customers',
                    'catalog',
                    'inventory',
                    'orders',
                    'processing',
                    'notifications',
                    'audit'
                )
                AND pg_get_userbyid(nspowner) = current_user
                """;

        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(),
                POSTGRES.getUsername(),
                POSTGRES.getPassword()
        );
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(schemaOwnershipQuery)) {

            resultSet.next();

            assertEquals(8, resultSet.getInt(1),
                    "All eight module schemas must exist and belong to the migration user");
        }
    }
}
