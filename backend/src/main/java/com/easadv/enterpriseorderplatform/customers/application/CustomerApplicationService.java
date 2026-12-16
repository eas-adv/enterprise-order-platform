package com.easadv.enterpriseorderplatform.customers.application;
import com.easadv.enterpriseorderplatform.audit.application.*;
import com.easadv.enterpriseorderplatform.customers.domain.*;
import com.easadv.enterpriseorderplatform.customers.infrastructure.*;
import com.easadv.enterpriseorderplatform.identity.application.CustomerIdentityRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;
@Service @Transactional
public class CustomerApplicationService implements CustomerDirectory {
 private final CustomerJpaRepository customers; private final CustomerIdentityRegistry identities;
 private final AuditRecorder audit; private final String configuredIssuer;
 public CustomerApplicationService(CustomerJpaRepository customers,CustomerIdentityRegistry identities,
  AuditRecorder audit,@Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String configuredIssuer) {
  this.customers=customers;this.identities=identities;this.audit=audit;this.configuredIssuer=configuredIssuer;
 }
 public Customer provision(CustomerProfileCommand command,String identitySubject,CustomerActor actor) {
  if(identitySubject==null||identitySubject.isBlank())throw new IllegalArgumentException("Identity subject is required");
  if(!configuredIssuer.equals(actor.issuer()))throw new IllegalArgumentException("Administrator issuer does not match configured issuer");
  Instant now=Instant.now();
  Customer customer=Customer.create(UUID.randomUUID(),command.type(),command.fullName(),command.legalName(),
   command.tradeName(),command.taxIdentifier(),command.email(),command.phone(),now);
  Customer saved=customers.saveAndFlush(CustomerJpaEntity.from(customer)).toDomain();
  identities.link(configuredIssuer,identitySubject,saved.id());
  audit.record(new AuditEvent(actor.issuer(),actor.subject(),"CUSTOMER_PROVISIONED","CUSTOMER",
   saved.id(),now,"type="+saved.type()+";status=ACTIVE"));
  return saved;
 }
 @Override
 @Transactional(readOnly=true)
 public CustomerSnapshot getOrderEligibleCustomer(UUID customerId) {
  Customer customer=customers.findById(customerId).map(CustomerJpaEntity::toDomain)
   .orElseThrow(CustomerNotFoundException::new);
  if(customer.status()!=CustomerStatus.ACTIVE) throw new CustomerNotEligibleException();
  return new CustomerSnapshot(customer.id(),customer.type().name(),customer.commercialName(),
   customer.taxIdentifier(),true);
 }
 @Transactional(readOnly=true)
 public Customer getOwnProfile(String issuer,String subject) {
  UUID id=resolveCustomerId(issuer,subject);
  return customers.findById(id).map(CustomerJpaEntity::toDomain).orElseThrow(CustomerNotFoundException::new);
 }
 public Customer updateOwnProfile(String issuer,String subject,CustomerProfileCommand command) {
  UUID id=resolveCustomerId(issuer,subject);
  Customer current=customers.findById(id).map(CustomerJpaEntity::toDomain).orElseThrow(CustomerNotFoundException::new);
  if(command.type()!=current.type())throw new IllegalArgumentException("Customer type cannot be changed");
  Instant now=Instant.now();
  Customer updated=current.updateProfile(command.fullName(),command.legalName(),command.tradeName(),
   command.taxIdentifier(),command.email(),command.phone(),now);
  Customer saved=customers.saveAndFlush(CustomerJpaEntity.from(updated)).toDomain();
  audit.record(new AuditEvent(issuer,subject,"CUSTOMER_PROFILE_UPDATED","CUSTOMER",saved.id(),now,"profile=updated"));
  return saved;
 }
 public Customer changeStatus(UUID id,CustomerStatus status,CustomerActor actor) {
  Customer current=customers.findById(id).map(CustomerJpaEntity::toDomain).orElseThrow(CustomerNotFoundException::new);
  Instant now=Instant.now(); Customer updated=current.changeStatus(status,now);
  Customer saved=customers.saveAndFlush(CustomerJpaEntity.from(updated)).toDomain();
  if(current.status()!=status) audit.record(new AuditEvent(actor.issuer(),actor.subject(),
   "CUSTOMER_STATUS_CHANGED","CUSTOMER",saved.id(),now,"from="+current.status()+";to="+status));
  return saved;
 }
 private UUID resolveCustomerId(String issuer,String subject) {
  if(!configuredIssuer.equals(issuer))throw new UnmappedCustomerIdentityException();
  return identities.findCustomerId(issuer,subject).orElseThrow(UnmappedCustomerIdentityException::new);
 }
}
