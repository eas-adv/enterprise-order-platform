package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.customers.domain.CustomerStatus;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerType;
import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditHistoryQuery;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class CustomerApplicationIntegrationTest {
    private static final String CUSTOMER_ISSUER = "http://localhost:8081/realms/enterprise-order-platform-customers";
    private static final String STAFF_ISSUER = "http://localhost:8081/realms/enterprise-order-platform";

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:19.0-alpine3.25")
            .withDatabaseName("enterprise_order_platform")
            .withUsername("eop_test")
            .withPassword("eop_test_password");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    CustomerApplicationService service;

    @Autowired
    AuditHistoryQuery auditHistory;

    @Autowired
    AuditRecorder auditRecorder;

    @Autowired
    CustomerStore customerStore;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JdbcTemplate jdbc;

    private CustomerProfileCommand profile(String cpf) {
        return new CustomerProfileCommand(CustomerType.INDIVIDUAL,
                "Ana Silva", null, null, cpf, "ana@example.com", "+5511999999999");
    }

    private CustomerActor admin() {
        return new CustomerActor(STAFF_ISSUER, "admin-subject");
    }

    @Test
    void provisionsCustomerIdentityAndAuditInOneApplicationFlow() {
        var customer = service.provision(profile("529.982.247-25"), "customer-subject-1", admin());
        assertEquals(CustomerStatus.ACTIVE, customer.status());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM identity.customer_identity_link WHERE customer_id=?",
                Integer.class, customer.id()));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",
                Integer.class, customer.id()));
        assertEquals("CUSTOMER_PROVISIONED", jdbc.queryForObject(
                "SELECT action FROM audit.audit_record WHERE aggregate_id=?", String.class, customer.id()));
        assertEquals(STAFF_ISSUER, jdbc.queryForObject(
                "SELECT actor_issuer FROM audit.audit_record WHERE aggregate_id=?", String.class, customer.id()));
        assertEquals("admin-subject", jdbc.queryForObject(
                "SELECT actor_subject FROM audit.audit_record WHERE aggregate_id=?", String.class, customer.id()));
        assertTrue(jdbc.queryForObject(
                "SELECT occurred_at IS NOT NULL FROM audit.audit_record WHERE aggregate_id=?",
                Boolean.class, customer.id()));
        assertEquals(customer.id(), service.getOwnProfile(CUSTOMER_ISSUER, "customer-subject-1").id());
    }

    @Test
    void taxIdentifierUniquenessIncludesSuspendedCustomers() {
        var customer = service.provision(profile("11144477735"), "customer-subject-2", admin());
        service.changeStatus(customer.id(), CustomerStatus.SUSPENDED, admin());
        assertThrows(DataIntegrityViolationException.class,
                () -> service.provision(profile("111.444.777-35"), "customer-subject-3", admin()));
    }

    @Test
    void alphanumericCnpjIsNormalizedAndUniqueInPostgreSql() {
        var legalEntity = new CustomerProfileCommand(CustomerType.LEGAL_ENTITY,
                null, "Banco do Brasil S.A.", null, "00.000.000/E08G-12",
                "pj@example.com", "+551133334444");
        var customer = service.provision(legalEntity, "customer-cnpj-alpha-1", admin());
        assertEquals("00000000E08G12", customer.taxIdentifier());

        var duplicate = new CustomerProfileCommand(CustomerType.LEGAL_ENTITY,
                null, "Banco do Brasil S.A.", null, "00.000.000/e08g-12",
                "pj2@example.com", "+551133334455");
        assertThrows(DataIntegrityViolationException.class,
                () -> service.provision(duplicate, "customer-cnpj-alpha-2", admin()));
    }

    @Test
    void suspendedCustomerIsNotExposedByOrderEligibilityContract() {
        var customer = service.provision(profile("39053344705"), "customer-subject-5", admin());
        service.changeStatus(customer.id(), CustomerStatus.SUSPENDED, admin());
        assertThrows(CustomerNotEligibleException.class,
                () -> service.getOrderEligibleCustomer(customer.id()));
    }

    @Test
    void auditRecordsCannotBeUpdatedDeletedOrTruncated() {
        var customer = service.provision(profile("98765432100"), "customer-subject-6", admin());
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "UPDATE audit.audit_record SET details='tampered' WHERE aggregate_id=?", customer.id()));
        assertThrows(DataAccessException.class, () -> jdbc.update(
                "DELETE FROM audit.audit_record WHERE aggregate_id=?", customer.id()));
        assertThrows(DataAccessException.class, () -> jdbc.execute("TRUNCATE TABLE audit.audit_record"));
    }

    @Test
    void unmappedExternalIdentityFailsClosed() {
        assertThrows(UnmappedCustomerIdentityException.class,
                () -> service.getOwnProfile(CUSTOMER_ISSUER, UUID.randomUUID().toString()));
    }

    @Test
    void statusChangesAreAudited() {
        var customer = service.provision(profile("45678912364"), "customer-subject-4", admin());
        service.changeStatus(customer.id(), CustomerStatus.SUSPENDED, admin());
        assertEquals(2, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?", Integer.class, customer.id()));
    }

    private String validCpf(String base) {
        int firstSum = 0;
        for (int i = 0; i < 9; i++) {
            firstSum += Character.digit(base.charAt(i), 10) * (10 - i);
        }
        int firstDigit = firstSum % 11 < 2 ? 0 : 11 - firstSum % 11;
        int secondSum = 0;
        for (int i = 0; i < 9; i++) {
            secondSum += Character.digit(base.charAt(i), 10) * (11 - i);
        }
        secondSum += firstDigit * 2;
        int secondDigit = secondSum % 11 < 2 ? 0 : 11 - secondSum % 11;
        return base + firstDigit + secondDigit;
    }

    private com.easadv.enterpriseorderplatform.customers.domain.Customer pendingCustomer(String cpf) {
        var now = Instant.now();
        var pending = com.easadv.enterpriseorderplatform.customers.domain.Customer.createPending(
                UUID.randomUUID(), CustomerType.INDIVIDUAL, "Pending Customer", null, null,
                cpf, "pending-" + cpf + "@example.com", "+5511999999999", now);
        return customerStore.save(pending);
    }

    @Test
    void administrativeDecisionsApplyAllowedLifecycleAndRecordStructuredAudit() {
        var customer = pendingCustomer(validCpf("812345670"));

        var approved = service.applyDecision(
                customer.id(), CustomerDecision.APPROVE, "  Documents verified  ", admin());
        assertEquals(CustomerStatus.ACTIVE, approved.status());

        var suspended = service.applyDecision(
                customer.id(), CustomerDecision.SUSPEND, "Risk review opened", admin());
        assertEquals(CustomerStatus.SUSPENDED, suspended.status());

        var reactivated = service.applyDecision(
                customer.id(), CustomerDecision.REACTIVATE, "Risk review cleared", admin());
        assertEquals(CustomerStatus.ACTIVE, reactivated.status());

        var history = service.getDecisionHistory(customer.id(), 0, 10);
        assertEquals(3, history.totalElements());
        assertEquals("CUSTOMER_APPROVED", history.entries().get(0).action());
        assertEquals("PENDING_APPROVAL", history.entries().get(0).from());
        assertEquals("ACTIVE", history.entries().get(0).to());
        assertEquals("Documents verified", history.entries().get(0).reason());
        assertEquals("admin-subject", history.entries().get(0).actorSubject());
        assertNotNull(history.entries().get(0).occurredAt());
        assertEquals("CUSTOMER_SUSPENDED", history.entries().get(1).action());
        assertEquals("CUSTOMER_REACTIVATED", history.entries().get(2).action());
    }

    @Test
    void rejectionIsTerminalAndHasItsOwnDecisionAction() {
        var customer = pendingCustomer(validCpf("812345671"));

        var rejected = service.applyDecision(
                customer.id(), CustomerDecision.REJECT, "Required documents were not provided", admin());

        assertEquals(CustomerStatus.REJECTED, rejected.status());
        assertThrows(com.easadv.enterpriseorderplatform.customers.domain.CustomerLifecycleConflictException.class,
                () -> service.applyDecision(customer.id(), CustomerDecision.APPROVE,
                        "Attempt to reverse rejection", admin()));
        var history = service.getDecisionHistory(customer.id(), 0, 10);
        assertEquals(1, history.totalElements());
        assertEquals("CUSTOMER_REJECTED", history.entries().getFirst().action());
    }

    @Test
    void administrativeDecisionValidatesReasonAndAuthenticatedActor() {
        var customer = pendingCustomer(validCpf("812345672"));

        assertThrows(IllegalArgumentException.class,
                () -> service.applyDecision(customer.id(), CustomerDecision.APPROVE, "  ", admin()));
        assertThrows(IllegalArgumentException.class,
                () -> service.applyDecision(customer.id(), CustomerDecision.APPROVE, "x".repeat(501), admin()));
        assertThrows(IllegalArgumentException.class,
                () -> service.applyDecision(customer.id(), CustomerDecision.APPROVE,
                        "Valid reason", new CustomerActor("https://untrusted.example", "admin")));
        assertThrows(IllegalArgumentException.class,
                () -> service.applyDecision(customer.id(), CustomerDecision.APPROVE,
                        "Valid reason", new CustomerActor(STAFF_ISSUER, " ")));

        assertEquals(CustomerStatus.PENDING_APPROVAL,
                customerStore.findById(customer.id()).orElseThrow().status());
        assertEquals(0, service.getDecisionHistory(customer.id(), 0, 10).totalElements());
    }

    @Test
    void decisionHistoryFiltersOutNonDecisionAuditEventsBeforePagination() {
        var customer = pendingCustomer(validCpf("812345673"));
        auditRecorder.record(new AuditEvent(
                STAFF_ISSUER, "admin-subject", "CUSTOMER_PROFILE_UPDATED", "CUSTOMER",
                customer.id(), Instant.now(), "profile=updated"));
        service.applyDecision(customer.id(), CustomerDecision.APPROVE, "Documents verified", admin());
        auditRecorder.record(new AuditEvent(
                STAFF_ISSUER, "admin-subject", "CUSTOMER_PROVISIONED", "CUSTOMER",
                customer.id(), Instant.now(), "legacy event"));

        var firstPage = service.getDecisionHistory(customer.id(), 0, 1);
        assertEquals(1, firstPage.totalElements());
        assertEquals(1, firstPage.totalPages());
        assertEquals(1, firstPage.entries().size());
        assertEquals("CUSTOMER_APPROVED", firstPage.entries().getFirst().action());
    }

    @Test
    void administrativeDecisionAuditFailureRollsBackCustomerStatus() {
        var customer = pendingCustomer(validCpf("812345674"));
        int auditBefore = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",
                Integer.class, customer.id());
        rejectAuditInserts();
        try {
            assertThrows(RuntimeException.class,
                    () -> service.applyDecision(customer.id(), CustomerDecision.APPROVE,
                            "Documents verified", admin()));
            assertEquals(CustomerStatus.PENDING_APPROVAL,
                    customerStore.findById(customer.id()).orElseThrow().status());
            assertEquals(auditBefore, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",
                    Integer.class, customer.id()));
        } finally {
            removeAuditFailure();
        }
    }

    @Test
    void auditHistoryQueryIsAggregateScopedChronologicalAndPaged() {
        var customer = service.provision(
                profile("22233344405"), "customer-audit-history", admin());
        service.changeStatus(customer.id(), CustomerStatus.SUSPENDED, admin());

        var firstPage = auditHistory.findByAggregate("CUSTOMER", customer.id(), 0, 1);
        var secondPage = auditHistory.findByAggregate("CUSTOMER", customer.id(), 1, 1);

        assertEquals(2, firstPage.totalElements());
        assertEquals(2, firstPage.totalPages());
        assertEquals(1, firstPage.entries().size());
        assertEquals(1, secondPage.entries().size());
        assertEquals("CUSTOMER_PROVISIONED", firstPage.entries().getFirst().action());
        assertEquals("CUSTOMER_STATUS_CHANGED", secondPage.entries().getFirst().action());
        assertTrue(firstPage.entries().getFirst().occurredAt()
                .compareTo(secondPage.entries().getFirst().occurredAt()) <= 0);
        assertEquals("admin-subject", firstPage.entries().getFirst().actorSubject());
        assertEquals(0, auditHistory.findByAggregate(
                "CUSTOMER", UUID.randomUUID(), 0, 10).totalElements());
    }

    @Test
    void auditHistoryPreservesStructuredMetadataAsJsonb() {
        var customer = service.provision(
                profile("33344455508"), "customer-structured-audit", admin());
        auditRecorder.record(new AuditEvent(
                STAFF_ISSUER,
                "admin-decision-subject",
                "CUSTOMER_APPROVED",
                "CUSTOMER",
                customer.id(),
                Instant.now(),
                "",
                Map.of("from", "PENDING_APPROVAL", "to", "ACTIVE",
                        "reason", "Documents reviewed and verified")));

        var history = auditHistory.findByAggregate("CUSTOMER", customer.id(), 0, 10);
        var decision = history.entries().getLast();

        assertEquals("CUSTOMER_APPROVED", decision.action());
        assertEquals("PENDING_APPROVAL", decision.metadata().get("from"));
        assertEquals("ACTIVE", decision.metadata().get("to"));
        assertEquals("Documents reviewed and verified", decision.metadata().get("reason"));
        assertEquals("object", jdbc.queryForObject(
                "SELECT jsonb_typeof(metadata) FROM audit.audit_record WHERE action='CUSTOMER_APPROVED' AND aggregate_id=?",
                String.class, customer.id()));
    }

    @Test
    void auditHistoryQueryRejectsInvalidPageSize() {
        assertThrows(IllegalArgumentException.class,
                () -> auditHistory.findByAggregate("CUSTOMER", UUID.randomUUID(), 0, 101));
    }

    @Test
    void auditFailureRollsBackCustomerProvisioningAndIdentityLink() {
        int auditBefore = jdbc.queryForObject("SELECT COUNT(*) FROM audit.audit_record", Integer.class);
        rejectAuditInserts();
        try {
            assertThrows(RuntimeException.class,
                    () -> service.provision(profile("96385274128"), "customer-audit-failure", admin()));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM customers.customer_profile WHERE tax_identifier=?",
                    Integer.class, validCpf("975318642")));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM identity.customer_identity_link WHERE subject='customer-audit-failure'",
                    Integer.class));
            assertEquals(auditBefore, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit.audit_record", Integer.class));
        } finally {
            removeAuditFailure();
        }
    }

    @Test
    void auditFailureRollsBackCustomerProfileAndLifecycleChanges() {
        var customer = service.provision(profile("74185296355"), "customer-audit-update", admin());
        rejectAuditInserts();
        try {
            var changed = new CustomerProfileCommand(CustomerType.INDIVIDUAL,
                    "Changed Name", null, null, "74185296355",
                    "changed@example.com", "+5511999999998");
            assertThrows(RuntimeException.class,
                    () -> service.updateOwnProfile(CUSTOMER_ISSUER, "customer-audit-update", changed));
            assertEquals("Ana Silva",
                    service.getOwnProfile(CUSTOMER_ISSUER, "customer-audit-update").commercialName());
            assertThrows(RuntimeException.class,
                    () -> service.changeStatus(customer.id(), CustomerStatus.SUSPENDED, admin()));
            assertEquals(CustomerStatus.ACTIVE,
                    service.getOwnProfile(CUSTOMER_ISSUER, "customer-audit-update").status());
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=?",
                    Integer.class, customer.id()));
        } finally {
            removeAuditFailure();
        }
    }

    private void rejectAuditInserts() {
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION audit.reject_customer_audit() RETURNS trigger
                LANGUAGE plpgsql AS $func$
                BEGIN RAISE EXCEPTION 'simulated customer audit failure'; END;
                $func$
                """);
        jdbc.execute("""
                CREATE TRIGGER trg_test_reject_customer_audit
                BEFORE INSERT ON audit.audit_record
                FOR EACH ROW EXECUTE FUNCTION audit.reject_customer_audit()
                """);
    }

    private void removeAuditFailure() {
        jdbc.execute("DROP TRIGGER IF EXISTS trg_test_reject_customer_audit ON audit.audit_record");
        jdbc.execute("DROP FUNCTION IF EXISTS audit.reject_customer_audit()");
    }

    @Test
    void invalidTaxIdentifierReturnsProblemDetail() throws Exception {
        String body = """
                {"type":"INDIVIDUAL","fullName":"Invalid User","taxIdentifier":"52998224724",
                 "email":"invalid@example.com","phone":"11988887777"}
                """;
        mockMvc.perform(post("/api/customers/me/onboarding")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("invalid-onboarding"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("invalid-customer-request"))
                .andExpect(jsonPath("$.detail").value("Tax identifier is invalid for customer type"));
    }

    @Test
    void unlinkedCustomerCanReadNotStartedOnboardingState() throws Exception {
        mockMvc.perform(get("/api/customers/me/onboarding")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("onboarding-not-started"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("NOT_STARTED"))
                .andExpect(jsonPath("$.customer").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void customerCanSubmitOnboardingAndCreatesPendingCustomerIdentityAndAuditAtomically() throws Exception {
        String taxIdentifier = validCpf("846201357");
        String body = """
                {"type":"INDIVIDUAL","fullName":" Ana Silva ","taxIdentifier":"%s",
                 "email":"ANA@example.com","phone":" +5511999999999 "}
                """.formatted(taxIdentifier);
        mockMvc.perform(post("/api/customers/me/onboarding")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("onboarding-new-customer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/customers/me/onboarding"))
                .andExpect(jsonPath("$.state").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.customer.commercialName").value("Ana Silva"))
                .andExpect(jsonPath("$.customer.taxIdentifier").value(taxIdentifier));

        UUID customerId = jdbc.queryForObject(
                "SELECT customer_id FROM identity.customer_identity_link WHERE issuer=? AND subject=?",
                UUID.class, CUSTOMER_ISSUER, "onboarding-new-customer");
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM customers.customer_profile WHERE id=? AND status='PENDING_APPROVAL'",
                Integer.class, customerId));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=? AND action='CUSTOMER_ONBOARDING_SUBMITTED'",
                Integer.class, customerId));
        assertEquals("onboarding-new-customer", jdbc.queryForObject(
                "SELECT actor_subject FROM audit.audit_record WHERE aggregate_id=?",
                String.class, customerId));
    }

    @Test
    void identicalOnboardingRetryReturnsExistingCustomerWithoutDuplicateRecords() throws Exception {
        String taxIdentifier = validCpf("735194826");
        String body = """
                {"type":"INDIVIDUAL","fullName":"Retry Customer","taxIdentifier":"%s",
                 "email":"retry@example.com","phone":"+5511999999999"}
                """.formatted(taxIdentifier);
        var request = post("/api/customers/me/onboarding")
                .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("onboarding-retry"))
                        .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                .contentType(MediaType.APPLICATION_JSON).content(body);

        String first = mockMvc.perform(request)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(post("/api/customers/me/onboarding")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("onboarding-retry"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertEquals(com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                .readTree(first).get("customer").get("id").asText(),
                com.fasterxml.jackson.databind.json.JsonMapper.builder().build()
                        .readTree(second).get("customer").get("id").asText());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM identity.customer_identity_link WHERE issuer=? AND subject=?",
                Integer.class, CUSTOMER_ISSUER, "onboarding-retry"));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE action='CUSTOMER_ONBOARDING_SUBMITTED' AND actor_subject=?",
                Integer.class, "onboarding-retry"));
    }

    @Test
    void changedOnboardingPayloadConflictsWithoutOverwritingExistingApplication() {
        String taxIdentifier = validCpf("624813579");
        service.submitOnboarding(CUSTOMER_ISSUER, "onboarding-changed", profile(taxIdentifier));
        var changed = new CustomerProfileCommand(CustomerType.INDIVIDUAL,
                "Different Name", null, null, taxIdentifier,
                "different@example.com", "+5511999999999");

        assertThrows(CustomerOnboardingAlreadyCompletedException.class,
                () -> service.submitOnboarding(CUSTOMER_ISSUER, "onboarding-changed", changed));
        assertEquals("Ana Silva", service.getOwnProfile(CUSTOMER_ISSUER, "onboarding-changed").commercialName());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM customers.customer_profile WHERE tax_identifier=?",
                Integer.class, taxIdentifier));
    }

    @Test
    void onboardingRequiresCustomerRole() throws Exception {
        mockMvc.perform(get("/api/customers/me/onboarding")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("onboarding-admin"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/customers/me/onboarding")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("onboarding-admin"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"INDIVIDUAL","fullName":"Blocked","taxIdentifier":"15935725819",
                                 "email":"blocked-onboarding@example.com","phone":"+5511999999999"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void onboardingAuditFailureRollsBackCustomerAndIdentityLink() {
        int auditBefore = jdbc.queryForObject("SELECT COUNT(*) FROM audit.audit_record", Integer.class);
        rejectAuditInserts();
        try {
            assertThrows(RuntimeException.class,
                    () -> service.submitOnboarding(CUSTOMER_ISSUER, "onboarding-audit-failure",
                            profile(validCpf("975318642"))));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM customers.customer_profile WHERE tax_identifier=?",
                    Integer.class, validCpf("975318642")));
            assertEquals(0, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM identity.customer_identity_link WHERE issuer=? AND subject=?",
                    Integer.class, CUSTOMER_ISSUER, "onboarding-audit-failure"));
            assertEquals(auditBefore, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit.audit_record", Integer.class));
        } finally {
            removeAuditFailure();
        }
    }

    @Test
    void concurrentIdenticalOnboardingSubmissionsCreateExactlyOneCustomer() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            var command = profile(validCpf("864209753"));
            java.util.concurrent.Callable<CustomerOnboardingSubmission> submit = () -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent onboarding test did not start");
                }
                return service.submitOnboarding(CUSTOMER_ISSUER, "onboarding-concurrent", command);
            };
            Future<CustomerOnboardingSubmission> first = executor.submit(submit);
            Future<CustomerOnboardingSubmission> second = executor.submit(submit);
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();

            CustomerOnboardingSubmission firstResult = first.get(30, TimeUnit.SECONDS);
            CustomerOnboardingSubmission secondResult = second.get(30, TimeUnit.SECONDS);

            assertEquals(firstResult.customer().id(), secondResult.customer().id());
            assertEquals(1, (firstResult.created() ? 1 : 0) + (secondResult.created() ? 1 : 0));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM customers.customer_profile WHERE tax_identifier=?",
                    Integer.class, validCpf("864209753")));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM identity.customer_identity_link WHERE issuer=? AND subject=?",
                    Integer.class, CUSTOMER_ISSUER, "onboarding-concurrent"));
            assertEquals(1, jdbc.queryForObject(
                    "SELECT COUNT(*) FROM audit.audit_record WHERE action='CUSTOMER_ONBOARDING_SUBMITTED' AND actor_subject=?",
                    Integer.class, "onboarding-concurrent"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void differentPrincipalsCannotRegisterTheSameTaxIdentifier() {
        String taxIdentifier = validCpf("951753852");
        service.submitOnboarding(CUSTOMER_ISSUER, "onboarding-tax-owner", profile(taxIdentifier));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.submitOnboarding(CUSTOMER_ISSUER, "onboarding-tax-duplicate", profile(taxIdentifier)));
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM customers.customer_profile WHERE tax_identifier=?",
                Integer.class, taxIdentifier));
    }


    @Test
    void customerCanReadOwnProfileThroughAuthenticatedEndpoint() throws Exception {
        var customer = service.provision(profile(validCpf("482615739")), "profile-get-own", admin());

        mockMvc.perform(get("/api/customers/me")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("profile-get-own"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customer.id().toString()))
                .andExpect(jsonPath("$.type").value("INDIVIDUAL"))
                .andExpect(jsonPath("$.fullName").value("Ana Silva"))
                .andExpect(jsonPath("$.taxIdentifier").value(validCpf("482615739")))
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void customerCanUpdateOwnProfileAndTheChangeIsAudited() throws Exception {
        var customer = service.provision(profile(validCpf("193847562")), "profile-put-own", admin());
        String body = """
                {"type":"INDIVIDUAL","fullName":"Updated Ana Silva","taxIdentifier":"%s",
                 "email":"UPDATED@example.com","phone":"+5511888888888"}
                """.formatted(validCpf("193847562"));

        mockMvc.perform(put("/api/customers/me")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("profile-put-own"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(customer.id().toString()))
                .andExpect(jsonPath("$.fullName").value("Updated Ana Silva"))
                .andExpect(jsonPath("$.email").value("updated@example.com"))
                .andExpect(jsonPath("$.phone").value("+5511888888888"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        var updated = service.getOwnProfile(CUSTOMER_ISSUER, "profile-put-own");
        assertEquals("Updated Ana Silva", updated.fullName());
        assertEquals("updated@example.com", updated.email());
        assertEquals(1, jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit.audit_record WHERE aggregate_id=? AND action='CUSTOMER_PROFILE_UPDATED'",
                Integer.class, customer.id()));
        assertEquals(CUSTOMER_ISSUER, jdbc.queryForObject(
                "SELECT actor_issuer FROM audit.audit_record WHERE aggregate_id=? AND action='CUSTOMER_PROFILE_UPDATED'",
                String.class, customer.id()));
        assertEquals("profile-put-own", jdbc.queryForObject(
                "SELECT actor_subject FROM audit.audit_record WHERE aggregate_id=? AND action='CUSTOMER_PROFILE_UPDATED'",
                String.class, customer.id()));
    }

    @Test
    void customerCannotChangeOwnCustomerTypeThroughProfileEndpoint() throws Exception {
        service.provision(profile(validCpf("572638419")), "profile-type-immutable", admin());
        String body = """
                {"type":"LEGAL_ENTITY","legalName":"Unexpected Company","taxIdentifier":"%s",
                 "email":"company@example.com","phone":"+5511999999999"}
                """.formatted(validCpf("572638419"));

        mockMvc.perform(put("/api/customers/me")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("profile-type-immutable"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("invalid-customer-request"));

        assertEquals("Ana Silva", service.getOwnProfile(
                CUSTOMER_ISSUER, "profile-type-immutable").commercialName());
    }

    @Test
    void ownProfileEndpointsRejectStaffIssuerAndNonCustomerRoles() throws Exception {
        mockMvc.perform(get("/api/customers/me")
                        .with(jwt().jwt(token -> token.claim("iss", STAFF_ISSUER).subject("staff-as-customer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/customers/me")
                        .with(jwt().jwt(token -> token.claim("iss", CUSTOMER_ISSUER).subject("admin-as-customer"))
                                .authorities(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"))))
                .andExpect(status().isForbidden());
    }


}
