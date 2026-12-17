package com.easadv.enterpriseorderplatform.processing.api;

import io.swagger.v3.oas.annotations.Operation;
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

    @Operation(summary = "Get fulfillment completion evidence", description = "CUSTOMER may read own order evidence; FULFILLMENT_OPERATOR and ADMINISTRATOR may read operational evidence. Other-customer evidence is hidden as 404.")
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

    @Operation(summary = "Complete fulfillment", description = "FULFILLMENT_OPERATOR or ADMINISTRATOR. Completes the full order atomically; optional proofReference is opaque and limited to 512 characters.")
    @PostMapping("/{orderId}/completion")
    @PreAuthorize("hasAnyRole('FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public ResponseEntity<Void> complete(@PathVariable UUID orderId,
                                         @Valid @RequestBody(required = false) ProcessingCompletionRequest request,
                                         @AuthenticationPrincipal Jwt jwt) {
        processing.complete(orderId, jwt.getIssuer().toString(), jwt.getSubject(),
                request == null ? null : request.proofReference());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Start order processing", description = "FULFILLMENT_OPERATOR or ADMINISTRATOR. Transitions a CONFIRMED order to PROCESSING.")
    @PostMapping("/{orderId}/start")
    @PreAuthorize("hasAnyRole('FULFILLMENT_OPERATOR','ADMINISTRATOR')")
    public ResponseEntity<Void> start(@PathVariable UUID orderId,
                                      @AuthenticationPrincipal Jwt jwt) {
        processing.start(orderId, jwt.getIssuer().toString(), jwt.getSubject());
        return ResponseEntity.noContent().build();
    }
}
