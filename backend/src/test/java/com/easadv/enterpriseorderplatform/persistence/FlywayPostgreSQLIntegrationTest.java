package com.easadv.enterpriseorderplatform.persistence;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.sql.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
@Testcontainers
class FlywayPostgreSQLIntegrationTest {
 private static final String POSTGRES_IMAGE="postgres:19.0-alpine3.25";
 @Container private static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer(POSTGRES_IMAGE)
  .withDatabaseName("enterprise_order_platform").withUsername("eop_test").withPassword("eop_test_password");
 @Test void shouldCreateAllModuleSchemasAndOrdersTablesOnPostgreSQL19() throws Exception {
  Flyway flyway=Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())
   .locations("classpath:db/migration").load();
  var result=flyway.migrate();
  assertEquals(11,result.migrationsExecuted,"All global migrations through the BFF session store V11 must execute");
  String query="""
   SELECT COUNT(*) FROM pg_namespace WHERE nspname IN
   ('identity','customers','catalog','inventory','orders','processing','notifications','audit','sessions')
   AND pg_get_userbyid(nspowner)=current_user
   """;
  try(Connection c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
   Statement s=c.createStatement();ResultSet rs=s.executeQuery(query)) {
   rs.next();assertEquals(8,rs.getInt(1),"All eight module schemas must belong to migration user");
  }
  try(Connection c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
   Statement s=c.createStatement();ResultSet rs=s.executeQuery("""
    SELECT data_type, udt_name FROM information_schema.columns
    WHERE table_schema='audit' AND table_name='audit_record' AND column_name='metadata'
    """)) {
   rs.next();
   assertEquals("jsonb",rs.getString("udt_name"),"Audit metadata must use PostgreSQL JSONB");
  }
  try(Connection c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
   Statement s=c.createStatement();ResultSet rs=s.executeQuery("""
    SELECT COUNT(*) FROM information_schema.tables
    WHERE (table_schema,table_name) IN
    (('customers','customer_profile'),('identity','customer_identity_link'),('audit','audit_record'),('catalog','product'),('inventory','stock_balance'),('inventory','stock_adjustment'),('inventory','stock_reservation'),('inventory','stock_reservation_line'),('orders','order_header'),('orders','order_line'),('orders','idempotency_record'),('processing','fulfillment_completion'),('sessions','browser_session'),('sessions','account_session'))
    """)) {
   rs.next();assertEquals(14,rs.getInt(1),"Business tables and both BFF session-store tables must exist");
  }
 }
}
