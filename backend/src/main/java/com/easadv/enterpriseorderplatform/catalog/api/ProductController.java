package com.easadv.enterpriseorderplatform.catalog.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.easadv.enterpriseorderplatform.catalog.application.*;
import com.easadv.enterpriseorderplatform.catalog.domain.Product;
import com.easadv.enterpriseorderplatform.catalog.domain.ProductStatus;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Catalog", description = "Product catalog and administrator product maintenance.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/products")
public class ProductController {
    private final ProductApplicationService products;

    public ProductController(ProductApplicationService products) {
        this.products = products;
    }

    @Operation(summary = "Create a product", description = "Administrator only. Creates and audits a catalog product.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ProductResponse create(@Valid @RequestBody ProductRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return ProductResponse.from(products.create(request.sku(), request.description(),
                request.priceAmount(), actor(jwt)));
    }

    @Operation(summary = "List products", description = "Any authenticated role. Defaults to ACTIVE products; INACTIVE or ALL filters require ADMINISTRATOR. Pagination is zero-based and size is 1–100.")
    @GetMapping
    public ProductPageResponse list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "sku") String sortBy,
            @RequestParam(defaultValue = "ASC") String direction,
            @RequestParam(required = false) String status,
            Authentication authentication
    ) {
        ProductStatus filter = ProductStatus.ACTIVE;
        if (status != null) {
            if (!"ACTIVE".equalsIgnoreCase(status) && !isAdministrator(authentication)) {
                throw new AccessDeniedException("Only administrators may request non-default product status filters");
            }
            if ("ALL".equalsIgnoreCase(status)) {
                filter = null;
            } else {
                try {
                    filter = ProductStatus.valueOf(status.toUpperCase(java.util.Locale.ROOT));
                } catch (IllegalArgumentException exception) {
                    throw new IllegalArgumentException("Product status filter must be ACTIVE, INACTIVE or ALL");
                }
            }
        }
        ProductPageRequest request = new ProductPageRequest(page, size, sortBy, direction);
        return ProductPageResponse.from(products.list(filter, request));
    }

    @Operation(summary = "Get a product", description = "Any authenticated role may read an active product. Inactive products are visible only to ADMINISTRATOR; other roles receive 404.")
    @GetMapping("/{productId}")
    public ProductResponse get(@PathVariable UUID productId, Authentication authentication) {
        Product product = products.getById(productId);
        if (product.status() == ProductStatus.INACTIVE && !isAdministrator(authentication)) {
            throw new ProductNotFoundException();
        }
        return ProductResponse.from(product);
    }

    @Operation(summary = "Update a product", description = "Administrator only. Updates catalog commercial fields and records the applicable audit event.")
    @PutMapping("/{productId}")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ProductResponse update(@PathVariable UUID productId,
                                  @Valid @RequestBody ProductRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return ProductResponse.from(products.update(productId, request.sku(),
                request.description(), request.priceAmount(), actor(jwt)));
    }

    @Operation(summary = "Change product status", description = "Administrator only. Activates or deactivates a catalog product.")
    @PatchMapping("/{productId}/status")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public ProductResponse changeStatus(@PathVariable UUID productId,
                                        @Valid @RequestBody ChangeProductStatusRequest request,
                                        @AuthenticationPrincipal Jwt jwt) {
        return ProductResponse.from(products.changeStatus(productId, request.status(), actor(jwt)));
    }

    private ProductActor actor(Jwt jwt) {
        return new ProductActor(jwt.getIssuer().toString(), jwt.getSubject());
    }

    private boolean isAdministrator(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMINISTRATOR"));
    }
}
