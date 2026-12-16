package com.easadv.enterpriseorderplatform.identity.application.contract;

import java.util.UUID;

/** Published identity-link creation contract for the Customers provisioning use case. */
public interface CustomerIdentityLinker {
    void link(String issuer, String subject, UUID customerId);
}
