package com.easadv.enterpriseorderplatform.catalog.application;

import com.easadv.enterpriseorderplatform.catalog.domain.Product;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

public interface ProductStore {
    Product save(Product product);
    Optional<Product> findById(UUID productId);
    Page<Product> findPage(ProductStatus status, Pageable pageable);
}
