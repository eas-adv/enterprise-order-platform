package com.easadv.enterpriseorderplatform.customers.application;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest @AutoConfigureMockMvc @ActiveProfiles("test") @Testcontainers
class CustomerApplicationIntegrationTest {
 private static final String ISSUER="http://localhost:8081/realms/enterprise-order-platform";
 @Container static final PostgreSQLContainer POSTGRES=new PostgreSQLContainer("postgres:19.0-alpine3.25")
  .withDatabaseName("enterprise_order_platform").withUsername("eop_test").withPassword("eop_test_password");
 @DynamicPropertySource static void database(DynamicPropertyRegistry r) {
  r.add("spring.datasource.url",POSTGRES::getJdbcUrl);r.add("spring.datasource.username",POSTGRES::getUsername);
  r.add("spring.datasource.password",POSTGRES::getPassword);
 }
 @Autowired CustomerApplicationService service;
 @Autowired MockMvc mockMvc;
 @Autowired JdbcTemplate jdbc;
 private CustomerProfileCommand profile(String cpf) {
  return new CustomerProfileCommand(com.easadv.enterpriseorderplatform.customers.domain.CustomerType.INDIVIDUAL,
   "Ana Silva",null,null,cpf,"ana@example.com","+5511999999999");
 }
 private CustomerActor admin() { return new CustomerActor(ISSUER,"admin-subject"); }
 @Test void provisionsCustomerIdentityAndAuditInOneApplicationFlow() {
  var c=service.provision(profile("529.982.247-25"),"customer-subject-1",admin());
  assertEquals(CustomerStatus.ACTIVE,c.status());
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM identity.customer_identity_link WHERE customer_id=?",Integer.class,c.id()));
  assertEquals(1,jdbc.queryForObject("SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",Integer.class,c.id()));
  assertEquals(c.id(),service.getOwnProfile(ISSUER,"customer-subject-1").id());
 }
 @Test void taxIdentifierUniquenessIncludesInactiveCustomers() {
  var c=service.provision(profile("11144477735"),"customer-subject-2",admin());
  service.changeStatus(c.id(),CustomerStatus.INACTIVE,admin());
  assertThrows(DataIntegrityViolationException.class,
   ()->service.provision(profile("111.444.777-35"),"customer-subject-3",admin()));
 }
 @Test void alphanumericCnpjIsNormalizedAndUniqueInPostgreSql() {
  var legalEntity=new CustomerProfileCommand(
   com.easadv.enterpriseorderplatform.customers.domain.CustomerType.LEGAL_ENTITY,
   null,"Banco do Brasil S.A.",null,"00.000.000/E08G-12","pj@example.com","+551133334444");
  var customer=service.provision(legalEntity,"customer-cnpj-alpha-1",admin());
  assertEquals("00000000E08G12",customer.taxIdentifier());
  var duplicate=new CustomerProfileCommand(
   com.easadv.enterpriseorderplatform.customers.domain.CustomerType.LEGAL_ENTITY,
   null,"Banco do Brasil S.A.",null,"00.000.000/e08g-12","pj2@example.com","+551133334455");
  assertThrows(DataIntegrityViolationException.class,
   ()->service.provision(duplicate,"customer-cnpj-alpha-2",admin()));
 }
 @Test void inactiveCustomerIsNotExposedByOrderEligibilityContract() {
  var c=service.provision(profile("39053344705"),"customer-subject-5",admin());
  service.changeStatus(c.id(),CustomerStatus.INACTIVE,admin());
  assertThrows(CustomerNotEligibleException.class,()->service.getOrderEligibleCustomer(c.id()));
 }
 @Test void auditRecordsCannotBeUpdatedOrDeleted() {
  var c=service.provision(profile("98765432100"),"customer-subject-6",admin());
  assertThrows(DataAccessException.class,()->jdbc.update("DELETE FROM audit.audit_record WHERE aggregate_id=?",c.id()));
 }
 @Test void unmappedExternalIdentityFailsClosed() {
  assertThrows(UnmappedCustomerIdentityException.class,
   ()->service.getOwnProfile(ISSUER,UUID.randomUUID().toString()));
 }
 @Test void statusChangesAreAudited() {
  var c=service.provision(profile("45678912364"),"customer-subject-4",admin());
  service.changeStatus(c.id(),CustomerStatus.INACTIVE,admin());
  assertEquals(2,jdbc.queryForObject("SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",Integer.class,c.id()));
 }
 @Test void customerRoleCannotProvisionAnotherCustomer() throws Exception {
  String body="""
   {"identitySubject":"blocked-subject","profile":{"type":"INDIVIDUAL","fullName":"Blocked User",
    "taxIdentifier":"32165498791","email":"blocked@example.com","phone":"11988887777"}}
   """;
  mockMvc.perform(post("/api/customers")
   .with(jwt().jwt(token->token.claim("iss",ISSUER).subject("customer-actor"))
    .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
   .contentType(MediaType.APPLICATION_JSON).content(body))
   .andExpect(status().isForbidden());
 }
 @Test void invalidTaxIdentifierReturnsProblemDetail() throws Exception {
  String body="""
   {"identitySubject":"invalid-subject","profile":{"type":"INDIVIDUAL","fullName":"Invalid User",
    "taxIdentifier":"52998224724","email":"invalid@example.com","phone":"11988887777"}}
   """;
  mockMvc.perform(post("/api/customers")
   .with(jwt().jwt(token->token.claim("iss",ISSUER).subject("admin-invalid"))
    .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")))
   .contentType(MediaType.APPLICATION_JSON).content(body))
   .andExpect(status().isBadRequest())
   .andExpect(jsonPath("$.status").value(400))
   .andExpect(jsonPath("$.code").value("invalid-customer"));
 }
 @Test void administratorCanProvisionAndCustomerCanReadOnlyLinkedProfile() throws Exception {
  String body="""
   {"identitySubject":"customer-api-subject","profile":{"type":"INDIVIDUAL","fullName":"API Customer",
    "taxIdentifier":"32165498791","email":"api@example.com","phone":"11988887777"}}
   """;
  mockMvc.perform(post("/api/customers")
   .with(jwt().jwt(token->token.claim("iss",ISSUER).subject("admin-api-subject"))
    .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")))
   .contentType(MediaType.APPLICATION_JSON).content(body))
   .andExpect(status().isCreated())
   .andExpect(jsonPath("$.commercialName").value("API Customer"));
  mockMvc.perform(get("/api/customers/me")
   .with(jwt().jwt(token->token.claim("iss",ISSUER).subject("customer-api-subject"))
    .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
   .andExpect(status().isOk())
   .andExpect(jsonPath("$.commercialName").value("API Customer"));
 }

}
