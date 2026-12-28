package com.easadv.enterpriseorderplatform.persistence;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.sql.*;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
@Testcontainers
class FlywayPostgreSQLIntegrationTest {
 private static final String POSTGRES_IMAGE="postgres:19.0-alpine3.25";
 @Container private static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer(POSTGRES_IMAGE)
  .withDatabaseName("enterprise_order_platform").withUsername("eop_test").withPassword("eop_test_password");
 @Test void shouldCreateAllModuleSchemasAndOrdersTablesOnPostgreSQL19() throws Exception {
  Flyway flyway=Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())
   .locations("classpath:db/migration").load();
  flyway.migrate();
  assertEquals(12,flyway.info().applied().length,"All global migrations through the BFF OIDC authorization request store V12 must be applied");
  String query="""
   SELECT COUNT(*) FROM pg_namespace WHERE nspname IN
   ('identity','customers','catalog','inventory','orders','processing','notifications','audit','sessions')
   AND pg_get_userbyid(nspowner)=current_user
   """;
  try(Connection c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
   Statement s=c.createStatement();ResultSet rs=s.executeQuery(query)) {
   rs.next();assertEquals(9,rs.getInt(1),"All nine module schemas must belong to migration user");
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
    (('customers','customer_profile'),('identity','customer_identity_link'),('audit','audit_record'),('catalog','product'),('inventory','stock_balance'),('inventory','stock_adjustment'),('inventory','stock_reservation'),('inventory','stock_reservation_line'),('orders','order_header'),('orders','order_line'),('orders','idempotency_record'),('processing','fulfillment_completion'),('sessions','browser_session'),('sessions','account_session'),('sessions','oidc_authorization_request'))
    """)) {
   rs.next();assertEquals(15,rs.getInt(1),"Business tables and all three BFF session-store tables must exist");
  }
 }
 @Test void shouldEnforceBrowserSessionOwnershipAndAccountLifecycle() throws Exception {
  Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())
   .locations("classpath:db/migration").load().migrate();
  UUID sessionId=UUID.randomUUID();
  UUID accountId=UUID.randomUUID();
  Instant now=Instant.now();
  try(Connection c=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword())) {
   try(PreparedStatement p=c.prepareStatement("""
    INSERT INTO sessions.browser_session
     (id,cookie_hash,context_version,created_at,last_seen_at,expires_at)
    VALUES (?,?,0,?,?,?)
    """)) {
    p.setObject(1,sessionId);p.setBytes(2,new byte[32]);
    p.setTimestamp(3,Timestamp.from(now));p.setTimestamp(4,Timestamp.from(now));
    p.setTimestamp(5,Timestamp.from(now.plusSeconds(3600)));p.executeUpdate();
   }
   insertAccountSession(c,accountId,sessionId,now);
   try(PreparedStatement p=c.prepareStatement(
    "UPDATE sessions.browser_session SET active_account_id=? WHERE id=?")) {
    p.setObject(1,accountId);p.setObject(2,sessionId);p.executeUpdate();
   }
   try(PreparedStatement p=c.prepareStatement(
    "DELETE FROM sessions.account_session WHERE id=?")) {
    p.setObject(1,accountId);p.executeUpdate();
   }
   try(PreparedStatement p=c.prepareStatement(
    "SELECT active_account_id FROM sessions.browser_session WHERE id=?")) {
    p.setObject(1,sessionId);
    try(ResultSet rs=p.executeQuery()) {rs.next();assertNull(rs.getObject(1),
     "Deleting an account must clear the active pointer in the same browser session");}
   }
   UUID secondAccountId=UUID.randomUUID();
   insertAccountSession(c,secondAccountId,sessionId,now);
   try(PreparedStatement p=c.prepareStatement(
    "DELETE FROM sessions.browser_session WHERE id=?")) {
    p.setObject(1,sessionId);p.executeUpdate();
   }
   try(PreparedStatement p=c.prepareStatement(
    "SELECT COUNT(*) FROM sessions.account_session WHERE browser_session_id=?")) {
    p.setObject(1,sessionId);
    try(ResultSet rs=p.executeQuery()) {rs.next();assertEquals(0,rs.getInt(1),
     "Deleting a browser session must cascade to its account token records");}
   }
  }
 }
 private static void insertAccountSession(Connection c,UUID accountId,UUID sessionId,Instant now)
  throws SQLException {
  try(PreparedStatement p=c.prepareStatement("""
   INSERT INTO sessions.account_session
    (id,browser_session_id,issuer,subject,client_id,realm,access_token_ciphertext,
     refresh_token_ciphertext,encryption_key_id,access_token_expires_at,created_at,updated_at)
   VALUES (?,?,?,?,?,?,?,?,?,?,?,?)
   """)) {
   p.setObject(1,accountId);p.setObject(2,sessionId);p.setString(3,"https://issuer.example/realm");
   p.setString(4,"subject-"+accountId);p.setString(5,"eop-bff");p.setString(6,"realm");
   p.setBytes(7,new byte[]{1});p.setBytes(8,new byte[]{2});p.setString(9,"test-key-v1");
   p.setTimestamp(10,Timestamp.from(now.plusSeconds(300)));
   p.setTimestamp(11,Timestamp.from(now));p.setTimestamp(12,Timestamp.from(now));
   p.executeUpdate();
  }
 }

}
