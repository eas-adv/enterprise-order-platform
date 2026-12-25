package com.easadv.enterpriseorderplatform.catalog.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryDirectory;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryProduct;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogInventoryProductPage;
import com.easadv.enterpriseorderplatform.catalog.application.contract.CatalogProductPageRequest;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.catalog.domain.Product;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
@Transactional
public class ProductApplicationService implements ProductDirectory, CatalogInventoryDirectory {
    private final ProductStore products;
    private final AuditRecorder audit;

    public ProductApplicationService(ProductStore products, AuditRecorder audit) {
        this.products = products;
        this.audit = audit;
    }

    public Product create(String sku, String description, java.math.BigDecimal price, ProductActor actor) {
        Instant now = Instant.now();
        Product product = Product.create(UUID.randomUUID(), sku, description, price, now);
        Product saved = products.save(product);
        audit.record(new AuditEvent(actor.issuer(), actor.subject(), "PRODUCT_CREATED",
                "PRODUCT", saved.id(), now, "sku=" + saved.sku() + ";currency=" + saved.currency()));
        return saved;
    }

    public Product update(UUID productId, String sku, String description,
                          java.math.BigDecimal price, ProductActor actor) {
        Product current = products.findById(productId).orElseThrow(ProductNotFoundException::new);
        Product updated = current.update(sku, description, price, Instant.now());
        boolean changed = !current.sku().equals(updated.sku())
                || !current.description().equals(updated.description())
                || current.price().compareTo(updated.price()) != 0;
        if (!changed) return current;
        Product saved = products.save(updated);
        audit.record(new AuditEvent(actor.issuer(), actor.subject(), "PRODUCT_UPDATED",
                "PRODUCT", saved.id(), saved.updatedAt(), "commercial-fields=updated"));
        return saved;
    }

    public Product changeStatus(UUID productId, ProductStatus status, ProductActor actor) {
        Product current = products.findById(productId).orElseThrow(ProductNotFoundException::new);
        if (current.status() == status) return current;
        Instant now = Instant.now();
        Product saved = products.save(current.changeStatus(status, now));
        audit.record(new AuditEvent(actor.issuer(), actor.subject(), "PRODUCT_STATUS_CHANGED",
                "PRODUCT", saved.id(), now, "from=" + current.status() + ";to=" + status));
        return saved;
    }

    @Transactional(readOnly = true)
    public Product getById(UUID productId) {
        return products.findById(productId).orElseThrow(ProductNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public ProductPage list(ProductStatus status, ProductPageRequest request) {
        return products.findPage(status, request);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean exists(UUID productId) {
        return products.findById(productId).isPresent();
    }

    @Override
    @Transactional(readOnly = true)
    public CatalogInventoryProductPage listProducts(CatalogProductPageRequest request, boolean includeInactive) {
        ProductStatus status = includeInactive ? null : ProductStatus.ACTIVE;
        ProductPage page = products.findPage(status, new ProductPageRequest(
                request.page(), request.size(), request.sortBy(), request.direction()));
        return new CatalogInventoryProductPage(page.content().stream()
                .map(product -> new CatalogInventoryProduct(product.id(), product.sku(),
                        product.description(), product.status().name()))
                .toList(), page.page(), page.size(), page.totalElements(), page.totalPages());
    }

    @Override
    @Transactional(readOnly = true)
    public ProductSnapshot getOrderEligibleProduct(UUID productId) {
        Product product = products.findById(productId).orElseThrow(ProductNotFoundException::new);
        if (!product.isEligibleForNewOrders()) throw new ProductNotEligibleException();
        return new ProductSnapshot(product.id(), product.sku(), product.description(),
                product.price(), product.currency());
    }
}
