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
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(classes=EnterpriseOrderPlatformApplication.class,webEnvironment=SpringBootTest.WebEnvironment.MOCK)
@ActiveProfiles("test") @Testcontainers
class SpringBootPersistenceIntegrationTest {
 @Container private static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer("postgres:19.0-alpine3.25")
  .withDatabaseName("enterprise_order_platform").withUsername("eop_test").withPassword("eop_test_password");
 @DynamicPropertySource static void configureDatabase(DynamicPropertyRegistry r) {
  r.add("spring.datasource.url",POSTGRES::getJdbcUrl);r.add("spring.datasource.username",POSTGRES::getUsername);
  r.add("spring.datasource.password",POSTGRES::getPassword);
 }
 @Autowired private JdbcTemplate jdbcTemplate;
 @Autowired private Flyway flyway;
 @Autowired private Environment environment;
 @Test void shouldStartSpringContextAndApplyFlywayMigrations() {
  assertNotNull(jdbcTemplate);assertNotNull(flyway);
  assertEquals(14,flyway.info().applied().length,"Spring Boot must apply all fourteen migrations through the provider refresh rejection cooldown V14");
  Integer schemaCount=jdbcTemplate.queryForObject("""
   SELECT COUNT(*) FROM pg_namespace WHERE nspname IN
   ('identity','customers','catalog','inventory','orders','processing','notifications','audit','sessions')
   """,Integer.class);
  assertEquals(9,schemaCount);
  assertEquals("false",environment.getProperty("spring.jpa.open-in-view"));
  assertEquals("validate",environment.getProperty("spring.jpa.hibernate.ddl-auto"));
  assertEquals("UTC",environment.getProperty("spring.jpa.properties.hibernate.jdbc.time_zone"));
 }
}
