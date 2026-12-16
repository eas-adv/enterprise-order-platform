package com.easadv.enterpriseorderplatform.catalog.application.contract;

import com.easadv.enterpriseorderplatform.catalog.application.ProductDirectory;
import com.easadv.enterpriseorderplatform.catalog.application.ProductSnapshot;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ProductOrderDirectoryAdapter implements ProductOrderDirectory {
    private final ProductDirectory delegate;

    public ProductOrderDirectoryAdapter(ProductDirectory delegate) {
        this.delegate = delegate;
    }

    @Override
    public OrderProductSnapshot getOrderEligibleProduct(UUID productId) {
        ProductSnapshot snapshot = delegate.getOrderEligibleProduct(productId);
        return new OrderProductSnapshot(snapshot.productId(), snapshot.sku(), snapshot.description(),
                snapshot.unitPrice(), snapshot.currency());
    }
}
