package com.easadv.enterpriseorderplatform.identity.infrastructure;

import com.easadv.enterpriseorderplatform.identity.application.CustomerIdentityRegistry;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLinker;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Component
public class JpaCustomerIdentityRegistry implements CustomerIdentityRegistry, CustomerIdentityLinker {
    private final CustomerIdentityLinkJpaRepository repository;
    private final EntityManager entityManager;

    public JpaCustomerIdentityRegistry(
            CustomerIdentityLinkJpaRepository repository,
            EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    @Override
    public void lockForOnboarding(String issuer, String subject) {
        String lockKey = issuer.length() + ":" + issuer + subject;
        entityManager.createNativeQuery(
                        "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtextextended(:lock_key, 0))) AS onboarding_lock")
                .setParameter("lock_key", lockKey)
                .getSingleResult();
    }

    @Override
    public void link(String issuer, String subject, UUID customerId) {
        repository.saveAndFlush(new CustomerIdentityLinkJpaEntity(issuer, subject, customerId, Instant.now()));
    }

    @Override
    public Optional<UUID> findCustomerId(String issuer, String subject) {
        return repository.findByIssuerAndSubject(issuer, subject)
                .map(CustomerIdentityLinkJpaEntity::customerId);
    }
}
