package com.easadv.enterpriseorderplatform.catalog.application;

import com.easadv.enterpriseorderplatform.catalog.domain.Product;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;

import java.util.Optional;
import java.util.UUID;

public interface ProductStore {
    Product save(Product product);
    Optional<Product> findById(UUID productId);
    ProductPage findPage(ProductStatus status, ProductPageRequest request);
}
