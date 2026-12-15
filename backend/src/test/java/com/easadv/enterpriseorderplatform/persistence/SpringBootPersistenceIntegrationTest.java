package com.easadv.enterpriseorderplatform.persistence;

import com.easadv.enterpriseorderplatform.EnterpriseOrderPlatformApplication;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(
        classes = EnterpriseOrderPlatformApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.MOCK
)
@ActiveProfiles("test")
@Testcontainers
class SpringBootPersistenceIntegrationTest {

    @Container
    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer("postgres:19.0-alpine3.25")
                    .withDatabaseName("enterprise_order_platform")
                    .withUsername("eop_test")
                    .withPassword("eop_test_password");

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private Flyway flyway;

    @Autowired
    private Environment environment;

    @Test
    void shouldStartSpringContextAndApplyFlywayMigrations() {
        assertNotNull(jdbcTemplate,
                "Spring must configure the JDBC datasource");

        assertNotNull(flyway,
                "Spring must configure the Flyway bean");

        assertEquals(1, flyway.info().applied().length,
                "Spring Boot must apply the initial Flyway migration");

        Integer schemaCount = jdbcTemplate.queryForObject(
                """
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
                """,
                Integer.class
        );

        assertEquals(8, schemaCount,
                "Spring Boot must create all eight module schemas");

        assertEquals("false",
                environment.getProperty("spring.jpa.open-in-view"),
                "Open Session in View must be disabled");

        assertEquals("validate",
                environment.getProperty("spring.jpa.hibernate.ddl-auto"),
                "Hibernate must validate the schema without generating DDL");

        assertEquals("UTC",
                environment.getProperty("spring.jpa.properties.hibernate.jdbc.time_zone"),
                "Hibernate JDBC timezone must be UTC");
    }
}
