package com.easadv.enterpriseorderplatform.identity.infrastructure;
import com.easadv.enterpriseorderplatform.identity.application.CustomerIdentityRegistry;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLinker;
import com.easadv.enterpriseorderplatform.identity.application.contract.CustomerIdentityLookup;
import org.springframework.stereotype.Component;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
@Component
public class JpaCustomerIdentityRegistry implements CustomerIdentityRegistry, CustomerIdentityLinker, CustomerIdentityLookup {
 private final CustomerIdentityLinkJpaRepository repository;
 public JpaCustomerIdentityRegistry(CustomerIdentityLinkJpaRepository repository) { this.repository=repository; }
 @Override public void link(String issuer,String subject,UUID customerId) {
  repository.saveAndFlush(new CustomerIdentityLinkJpaEntity(issuer,subject,customerId,Instant.now()));
 }
 @Override public Optional<UUID> findCustomerId(String issuer,String subject) {
  return repository.findByIssuerAndSubject(issuer,subject).map(CustomerIdentityLinkJpaEntity::customerId);
 }
}
