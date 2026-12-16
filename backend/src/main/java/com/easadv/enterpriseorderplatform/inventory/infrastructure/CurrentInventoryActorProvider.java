package com.easadv.enterpriseorderplatform.inventory.infrastructure;

import com.easadv.enterpriseorderplatform.inventory.application.InventoryActor;
import com.easadv.enterpriseorderplatform.inventory.application.InventoryActorProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class CurrentInventoryActorProvider implements InventoryActorProvider {
    @Override
    public InventoryActor currentActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)
                || jwt.getIssuer() == null || jwt.getSubject() == null) {
            throw new IllegalStateException("A validated JWT actor is required for Inventory operations");
        }
        return new InventoryActor(jwt.getIssuer().toString(), jwt.getSubject());
    }
}
