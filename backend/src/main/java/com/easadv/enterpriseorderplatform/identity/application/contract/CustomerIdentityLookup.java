package com.easadv.enterpriseorderplatform.identity.application.contract;

import java.util.Optional;
import java.util.UUID;

/** Published read-only identity-to-customer lookup contract. */
public interface CustomerIdentityLookup {
    Optional<UUID> findCustomerId(String issuer, String subject);
}
