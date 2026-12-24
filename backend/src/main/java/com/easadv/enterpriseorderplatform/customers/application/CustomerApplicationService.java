package com.easadv.enterpriseorderplatform.customers.application;

import com.easadv.enterpriseorderplatform.audit.application.*;
import com.easadv.enterpriseorderplatform.customers.domain.*;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLinker;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLookup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class CustomerApplicationService implements CustomerDirectory {
    private static final Set<String> CUSTOMER_DECISION_ACTIONS = Set.of(
            "CUSTOMER_APPROVED",
            "CUSTOMER_REJECTED",
            "CUSTOMER_SUSPENDED",
            "CUSTOMER_REACTIVATED");

    private final CustomerStore customers;
    private final CustomerIdentityLookup identities;
    private final CustomerIdentityLinker identityLinker;
    private final AuditRecorder audit;
    private final AuditHistoryQuery auditHistory;
    private final String customerIssuer;
    private final String staffIssuer;

    public CustomerApplicationService(
            CustomerStore customers,
            CustomerIdentityLookup identities,
            CustomerIdentityLinker identityLinker,
            AuditRecorder audit,
            AuditHistoryQuery auditHistory,
            @Value("${app.security.customer.issuer-uri}") String customerIssuer,
            @Value("${app.security.staff.issuer-uri}") String staffIssuer) {
        this.customers = customers;
        this.identities = identities;
        this.identityLinker = identityLinker;
        this.audit = audit;
        this.auditHistory = auditHistory;
        this.customerIssuer = customerIssuer;
        this.staffIssuer = staffIssuer;
    }

    public Customer provision(CustomerProfileCommand command, String identitySubject, CustomerActor actor) {
        if (identitySubject == null || identitySubject.isBlank()) {
            throw new IllegalArgumentException("Identity subject is required");
        }
        validateActor(actor);
        Instant now = Instant.now();
        Customer customer = Customer.create(UUID.randomUUID(), command.type(), command.fullName(), command.legalName(),
                command.tradeName(), command.taxIdentifier(), command.email(), command.phone(), now);
        Customer saved = customers.save(customer);
        identityLinker.link(customerIssuer, identitySubject, saved.id());
        audit.record(new AuditEvent(actor.issuer(), actor.subject(), "CUSTOMER_PROVISIONED", "CUSTOMER",
                saved.id(), now, "type=" + saved.type() + ";status=ACTIVE"));
        return saved;
    }

    @Transactional(readOnly = true)
    public CustomerOnboardingState getOnboardingState(String issuer, String subject) {
        validateCustomerIdentity(issuer, subject);
        UUID customerId = identities.findCustomerId(issuer, subject).orElse(null);
        if (customerId == null) {
            return new CustomerOnboardingState("NOT_STARTED", null);
        }
        Customer customer = customers.findById(customerId).orElseThrow(CustomerNotFoundException::new);
        return new CustomerOnboardingState(customer.status().name(), customer);
    }

    public CustomerOnboardingSubmission submitOnboarding(
            String issuer, String subject, CustomerProfileCommand command) {
        validateCustomerIdentity(issuer, subject);
        identityLinker.lockForOnboarding(issuer, subject);

        UUID existingId = identities.findCustomerId(issuer, subject).orElse(null);
        if (existingId != null) {
            Customer existing = customers.findById(existingId).orElseThrow(CustomerNotFoundException::new);
            Customer candidate = pendingCustomer(command);
            if (!sameProfile(existing, candidate)) {
                throw new CustomerOnboardingAlreadyCompletedException();
            }
            return new CustomerOnboardingSubmission(existing, false);
        }

        Customer pending = pendingCustomer(command);
        Customer saved = customers.save(pending);
        identityLinker.link(issuer, subject, saved.id());
        audit.record(new AuditEvent(
                issuer,
                subject,
                "CUSTOMER_ONBOARDING_SUBMITTED",
                "CUSTOMER",
                saved.id(),
                pending.createdAt(),
                "",
                Map.of("type", saved.type().name(), "status", saved.status().name())));
        return new CustomerOnboardingSubmission(saved, true);
    }

    private Customer pendingCustomer(CustomerProfileCommand command) {
        Instant now = Instant.now();
        return Customer.createPending(
                UUID.randomUUID(),
                command.type(),
                command.fullName(),
                command.legalName(),
                command.tradeName(),
                command.taxIdentifier(),
                command.email(),
                command.phone(),
                now);
    }

    private boolean sameProfile(Customer left, Customer right) {
        return left.type() == right.type()
                && java.util.Objects.equals(left.fullName(), right.fullName())
                && java.util.Objects.equals(left.legalName(), right.legalName())
                && java.util.Objects.equals(left.tradeName(), right.tradeName())
                && left.taxIdentifier().equals(right.taxIdentifier())
                && left.email().equals(right.email())
                && left.phone().equals(right.phone());
    }

    private void validateCustomerIdentity(String issuer, String subject) {
        if (issuer == null || subject == null || subject.isBlank() || !customerIssuer.equals(issuer)) {
            throw new UnmappedCustomerIdentityException();
        }
    }

    @Override
    @Transactional(readOnly = true)
    public CustomerSnapshot getOrderEligibleCustomer(UUID customerId) {
        Customer customer = customers.findById(customerId).orElseThrow(CustomerNotFoundException::new);
        if (customer.status() != CustomerStatus.ACTIVE) {
            throw new CustomerNotEligibleException();
        }
        return new CustomerSnapshot(customer.id(), customer.type().name(), customer.commercialName(),
                customer.taxIdentifier());
    }

    @Transactional(readOnly = true)
    public CustomerPage listForAdministration(CustomerStatus status, CustomerPageRequest request) {
        return customers.findPage(status, request);
    }

    @Transactional(readOnly = true)
    public Customer getForAdministration(UUID customerId) {
        return customers.findById(customerId).orElseThrow(CustomerNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public Customer getOwnProfile(String issuer, String subject) {
        UUID id = resolveCustomerId(issuer, subject);
        return customers.findById(id).orElseThrow(CustomerNotFoundException::new);
    }

    public Customer updateOwnProfile(String issuer, String subject, CustomerProfileCommand command) {
        UUID id = resolveCustomerId(issuer, subject);
        Customer current = customers.findById(id).orElseThrow(CustomerNotFoundException::new);
        if (command.type() != current.type()) {
            throw new IllegalArgumentException("Customer type cannot be changed");
        }
        Instant now = Instant.now();
        Customer updated = current.updateProfile(command.fullName(), command.legalName(), command.tradeName(),
                command.taxIdentifier(), command.email(), command.phone(), now);
        Customer saved = customers.save(updated);
        audit.record(new AuditEvent(issuer, subject, "CUSTOMER_PROFILE_UPDATED", "CUSTOMER", saved.id(), now,
                "profile=updated"));
        return saved;
    }

    /**
     * Applies one explicit administrative decision and appends its audit event atomically.
     */
    public Customer applyDecision(UUID customerId, CustomerDecision decision, String reason, CustomerActor actor) {
        if (decision == null) {
            throw new IllegalArgumentException("Customer decision is required");
        }
        validateActor(actor);
        String normalizedReason = validateDecisionReason(reason);

        Customer current = customers.findById(customerId).orElseThrow(CustomerNotFoundException::new);
        Instant now = Instant.now();
        Customer updated = current.changeStatus(decision.targetStatus(), now);
        Customer saved = customers.save(updated);

        audit.record(new AuditEvent(
                actor.issuer(),
                actor.subject(),
                decision.auditAction(),
                "CUSTOMER",
                saved.id(),
                now,
                "",
                Map.of(
                        "from", current.status().name(),
                        "to", saved.status().name(),
                        "reason", normalizedReason)));
        return saved;
    }

    /**
     * Returns only lifecycle decision events; profile, provisioning and other audit events are excluded
     * by the Audit application query itself before pagination is applied.
     */
    @Transactional(readOnly = true)
    public CustomerDecisionHistoryPage getDecisionHistory(UUID customerId, int page, int size) {
        if (customers.findById(customerId).isEmpty()) {
            throw new CustomerNotFoundException();
        }
        AuditHistoryPage history = auditHistory.findByAggregateAndActions(
                "CUSTOMER", customerId, CUSTOMER_DECISION_ACTIONS, page, size);
        var entries = history.entries().stream()
                .map(entry -> new CustomerDecisionHistoryEntry(
                        entry.id(),
                        entry.action(),
                        entry.actorIssuer(),
                        entry.actorSubject(),
                        entry.occurredAt(),
                        entry.metadata().get("from"),
                        entry.metadata().get("to"),
                        entry.metadata().get("reason")))
                .toList();
        return new CustomerDecisionHistoryPage(
                entries, history.page(), history.size(), history.totalElements(), history.totalPages());
    }

    public Customer changeStatus(UUID id, CustomerStatus status, CustomerActor actor) {
        validateActor(actor);
        Customer current = customers.findById(id).orElseThrow(CustomerNotFoundException::new);
        Instant now = Instant.now();
        Customer updated = current.changeStatus(status, now);
        Customer saved = customers.save(updated);
        if (current.status() != status) {
            audit.record(new AuditEvent(actor.issuer(), actor.subject(),
                    "CUSTOMER_STATUS_CHANGED", "CUSTOMER", saved.id(), now,
                    "from=" + current.status() + ";to=" + status));
        }
        return saved;
    }

    private String validateDecisionReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Decision reason is required");
        }
        String normalized = reason.trim();
        if (normalized.length() > 500) {
            throw new IllegalArgumentException("Decision reason must not exceed 500 characters");
        }
        return normalized;
    }

    private void validateActor(CustomerActor actor) {
        if (actor == null || actor.issuer() == null || actor.issuer().isBlank()
                || !staffIssuer.equals(actor.issuer())
                || actor.subject() == null || actor.subject().isBlank()) {
            throw new IllegalArgumentException("Authenticated administrator identity is invalid");
        }
    }

    private UUID resolveCustomerId(String issuer, String subject) {
        if (!customerIssuer.equals(issuer)) {
            throw new UnmappedCustomerIdentityException();
        }
        return identities.findCustomerId(issuer, subject).orElseThrow(UnmappedCustomerIdentityException::new);
    }
}
