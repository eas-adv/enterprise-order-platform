package com.easadv.enterpriseorderplatform.catalog.infrastructure;

import com.easadv.enterpriseorderplatform.catalog.application.ProductPage;
import com.easadv.enterpriseorderplatform.catalog.application.ProductPageRequest;
import com.easadv.enterpriseorderplatform.catalog.application.ProductStore;
import com.easadv.enterpriseorderplatform.catalog.domain.Product;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class JpaProductStore implements ProductStore {
    private final ProductJpaRepository repository;

    JpaProductStore(ProductJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Product save(Product product) {
        return repository.saveAndFlush(ProductJpaEntity.from(product)).toDomain();
    }

    @Override
    public Optional<Product> findById(UUID productId) {
        return repository.findById(productId).map(ProductJpaEntity::toDomain);
    }

    @Override
    public ProductPage findPage(ProductStatus status, ProductPageRequest request) {
        Sort.Direction direction = Sort.Direction.valueOf(request.direction());
        PageRequest pageRequest = PageRequest.of(request.page(), request.size(),
                Sort.by(direction, request.sortBy()));
        Page<ProductJpaEntity> page = status == null
                ? repository.findAll(pageRequest)
                : repository.findAllByStatus(status, pageRequest);
        return new ProductPage(page.getContent().stream().map(ProductJpaEntity::toDomain).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }
}
