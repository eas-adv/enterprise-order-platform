package com.easadv.enterpriseorderplatform.customers.domain;

import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CustomerTest {
    private static final Instant NOW = Instant.parse("2026-12-16T12:00:00Z");

    @Test
    void individualUsesFullNameAndNormalizesEmail() {
        var customer = Customer.create(UUID.randomUUID(), CustomerType.INDIVIDUAL,
                "Ana Silva", null, null, "52998224725", "ANA@example.com", "11999999999", NOW);
        assertEquals("Ana Silva", customer.commercialName());
        assertEquals("ana@example.com", customer.email());
        assertEquals(CustomerStatus.ACTIVE, customer.status());
    }

    @Test
    void onboardingCreatesPendingApprovalCustomer() {
        var customer = Customer.createPending(UUID.randomUUID(), CustomerType.INDIVIDUAL,
                "Ana Silva", null, null, "52998224725", "ana@example.com", "11999999999", NOW);
        assertEquals(CustomerStatus.PENDING_APPROVAL, customer.status());
    }

    @Test
    void legalEntityUsesTradeNameWhenPresent() {
        var customer = Customer.create(UUID.randomUUID(), CustomerType.LEGAL_ENTITY,
                null, "Banco do Brasil S.A.", "Banco do Brasil",
                "00000000E08G12", "pj@example.com", "1133334444", NOW);
        assertEquals("Banco do Brasil", customer.commercialName());
    }

    @Test
    void legalEntityFallsBackToLegalName() {
        var customer = Customer.create(UUID.randomUUID(), CustomerType.LEGAL_ENTITY,
                null, "Empresa Exemplo Ltda", null,
                "11222333000181", "financeiro@example.com", "1133334444", NOW);
        assertEquals("Empresa Exemplo Ltda", customer.commercialName());
    }

    @Test
    void individualRequiresFullName() {
        assertThrows(IllegalArgumentException.class, () -> Customer.create(UUID.randomUUID(),
                CustomerType.INDIVIDUAL, null, null, null, "52998224725",
                "a@example.com", "11999999999", NOW));
    }

    @Test
    void lifecycleAllowsOnlyApprovedTransitions() {
        var pending = Customer.createPending(UUID.randomUUID(), CustomerType.INDIVIDUAL,
                "Ana Silva", null, null, "52998224725", "a@example.com", "11999999999", NOW);
        var active = pending.changeStatus(CustomerStatus.ACTIVE, NOW.plusSeconds(1));
        var suspended = active.changeStatus(CustomerStatus.SUSPENDED, NOW.plusSeconds(2));
        var reactivated = suspended.changeStatus(CustomerStatus.ACTIVE, NOW.plusSeconds(3));
        assertEquals(CustomerStatus.ACTIVE, reactivated.status());
        assertThrows(CustomerLifecycleConflictException.class,
                () -> pending.changeStatus(CustomerStatus.SUSPENDED, NOW.plusSeconds(4)));
        assertThrows(CustomerLifecycleConflictException.class,
                () -> active.changeStatus(CustomerStatus.ACTIVE, NOW.plusSeconds(5)));
        assertThrows(CustomerLifecycleConflictException.class,
                () -> active.changeStatus(CustomerStatus.REJECTED, NOW.plusSeconds(6)));
        assertThrows(CustomerLifecycleConflictException.class,
                () -> reactivated.changeStatus(CustomerStatus.PENDING_APPROVAL, NOW.plusSeconds(7)));
    }

    @Test
    void rejectedCustomerIsTerminal() {
        var pending = Customer.createPending(UUID.randomUUID(), CustomerType.INDIVIDUAL,
                "Ana Silva", null, null, "52998224725", "a@example.com", "11999999999", NOW);
        var rejected = pending.changeStatus(CustomerStatus.REJECTED, NOW.plusSeconds(1));
        assertThrows(CustomerLifecycleConflictException.class,
                () -> rejected.changeStatus(CustomerStatus.ACTIVE, NOW.plusSeconds(2)));
    }
}
