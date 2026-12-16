package com.easadv.enterpriseorderplatform.identity.application;
import java.util.Optional;
import java.util.UUID;
public interface CustomerIdentityRegistry {
 void link(String issuer,String subject,UUID customerId);
 Optional<UUID> findCustomerId(String issuer,String subject);
}
