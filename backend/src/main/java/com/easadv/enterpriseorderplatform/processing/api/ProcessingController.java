package com.easadv.enterpriseorderplatform.processing.api;

import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.easadv.enterpriseorderplatform.processing.application.ProcessingApplicationService;
import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@Tag(name = "Processing", description = "Order processing transitions and fulfillment completion evidence.")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/processing/orders")
public class ProcessingController {
    private final ProcessingApplicationService processing;

    public ProcessingController(ProcessingApplicationService processing) {
        this.processing = processing;
    }

    @GetMapping("/{orderId}/completion")
    @PreAuthorize("hasAnyRole('CUSTOMER','FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public ResponseEntity<FulfillmentCompletionResponse> getCompletion(
            @PathVariable UUID orderId, @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        boolean operationsRole = authentication.getAuthorities().contains(
                new SimpleGrantedAuthority("ROLE_FULFILLMENT_OPERATOR"))
                || authentication.getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMINISTRATOR"));
        boolean customerRole = !operationsRole && authentication.getAuthorities().contains(
                new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        var completion = processing.getCompletion(orderId, jwt.getIssuer().toString(),
                jwt.getSubject(), customerRole);
        return ResponseEntity.ok(new FulfillmentCompletionResponse(
                completion.fulfillmentMethod(), completion.completedAt(), completion.proofReference()));
    }

    @PostMapping("/{orderId}/completion")
    @PreAuthorize("hasAnyRole('FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public ResponseEntity<Void> complete(@PathVariable UUID orderId,
                                         @Valid @RequestBody(required = false) ProcessingCompletionRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        processing.complete(orderId, jwt.getIssuer().toString(), jwt.getSubject(),
                request == null ? null : request.proofReference());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{orderId}/start")
    @PreAuthorize("hasAnyRole('FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public ResponseEntity<Void> start(@PathVariable UUID orderId,
                                      @AuthenticationPrincipal Jwt jwt) {
        processing.start(orderId, jwt.getIssuer().toString(), jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}
