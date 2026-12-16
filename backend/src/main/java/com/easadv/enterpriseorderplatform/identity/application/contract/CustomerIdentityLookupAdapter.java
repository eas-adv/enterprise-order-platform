package com.easadv.enterpriseorderplatform.identity.application.contract;

import com.easadv.enterpriseorderplatform.identity.application.CustomerIdentityRegistry;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class CustomerIdentityLookupAdapter implements CustomerIdentityLookup {
    private final CustomerIdentityRegistry delegate;

    public CustomerIdentityLookupAdapter(CustomerIdentityRegistry delegate) {
        this.delegate = delegate;
    }

    @Override
    public Optional<UUID> findCustomerId(String issuer, String subject) {
        return delegate.findCustomerId(issuer, subject);
    }
}
