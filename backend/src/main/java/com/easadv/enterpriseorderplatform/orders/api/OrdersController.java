package com.easadv.enterpriseorderplatform.orders.api;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.easadv.enterpriseorderplatform.orders.application.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Orders", description = "Customer order placement and authorized order queries/cancellation.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/orders")
public class OrdersController {
    private final OrderPlacementService orders;
    public OrdersController(OrderPlacementService orders) { this.orders = orders; }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<String> place(@RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody PlaceOrderRequest request, @AuthenticationPrincipal Jwt jwt) {
        PlaceOrderCommand command = new PlaceOrderCommand(request.fulfillmentMethod(),
                request.lines().stream().map(line -> new OrderLineCommand(line.productId(), line.quantity())).toList(),
                request.deliveryAddress() == null ? null : new OrderDeliveryAddressCommand(
                        request.deliveryAddress().postalCode(), request.deliveryAddress().street(),
                        request.deliveryAddress().number(), request.deliveryAddress().district(),
                        request.deliveryAddress().city(), request.deliveryAddress().state(),
                        request.deliveryAddress().country(), request.deliveryAddress().complement(),
                        request.deliveryAddress().recipient()));
        String body = orders.place(jwt.getIssuer().toString(), jwt.getSubject(), key, command);
        return ResponseEntity.status(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    @PostMapping("/{orderId}/cancellation")
    @PreAuthorize("hasAnyRole('CUSTOMER','FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public ResponseEntity<Void> cancel(@PathVariable UUID orderId,
            @Valid @RequestBody CancelOrderRequest request,
            @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        boolean administrator = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMINISTRATOR"));
        boolean operator = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_FULFILLMENT_OPERATOR"));
        boolean customer = !administrator && !operator && authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"));
        orders.cancel(jwt.getIssuer().toString(), jwt.getSubject(), orderId,
                customer, administrator, request.reason(), request.note());
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CUSTOMER','FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public OrderPageResponse list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String direction, Authentication authentication) {
        boolean customer = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"));
        OrderPageView result = orders.list(jwt.getIssuer().toString(), jwt.getSubject(), customer, page, size, sort, direction);
        return new OrderPageResponse(result.content().stream().map(v -> new OrderSummaryResponse(
                v.id(), v.status(), v.fulfillmentMethod(), v.total(), v.currency(), v.createdAt())).toList(),
                result.page(), result.size(), result.totalElements(), result.totalPages());
    }

    @GetMapping("/{orderId}")
    @PreAuthorize("hasAnyRole('CUSTOMER','FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public OrderResponse get(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        boolean customer = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"));
        OrderDetailView v = orders.get(jwt.getIssuer().toString(), jwt.getSubject(), customer, orderId);
        DeliveryAddressResponse address = v.deliveryAddress() == null ? null : new DeliveryAddressResponse(
                v.deliveryAddress().postalCode(), v.deliveryAddress().street(), v.deliveryAddress().number(),
                v.deliveryAddress().district(), v.deliveryAddress().city(), v.deliveryAddress().state(),
                v.deliveryAddress().country(), v.deliveryAddress().complement(), v.deliveryAddress().recipient());
        return new OrderResponse(v.id(), v.customerId(), v.customerCommercialName(), v.status(),
                v.fulfillmentMethod(), address, v.total(), v.currency(), v.createdAt(),
                v.lines().stream().map(line -> new OrderLineResponse(line.productId(), line.sku(),
                        line.description(), line.quantity(), line.unitPrice(), line.lineTotal(), line.currency())).toList());
    }
}
