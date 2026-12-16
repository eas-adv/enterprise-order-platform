package com.easadv.enterpriseorderplatform.orders.api;

import com.easadv.enterpriseorderplatform.orders.application.OrderPlacementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrdersController {
    private final OrderPlacementService orders;
    public OrdersController(OrderPlacementService orders) { this.orders = orders; }

    @PostMapping
    @PreAuthorize("hasRole('CUSTOMER')")
    public ResponseEntity<String> place(@RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody PlaceOrderRequest request, @AuthenticationPrincipal Jwt jwt) {
        String body = orders.place(jwt.getIssuer().toString(), jwt.getSubject(), key, request);
        return ResponseEntity.status(HttpStatus.CREATED).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('CUSTOMER','FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public OrderPageResponse list(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "desc") String direction) {
        boolean customer = jwt.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"));
        return orders.list(jwt.getIssuer().toString(), jwt.getSubject(), customer, page, size, sort, direction);
    }

    @GetMapping("/{orderId}")
    @PreAuthorize("hasAnyRole('CUSTOMER','FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public OrderResponse get(@PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt) {
        boolean customer = jwt.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_CUSTOMER"));
        return orders.get(jwt.getIssuer().toString(), jwt.getSubject(), customer, orderId);
    }
}
