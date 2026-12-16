package com.easadv.enterpriseorderplatform.processing.api;

import com.easadv.enterpriseorderplatform.processing.application.ProcessingApplicationService;
import org.springframework.http.ResponseEntity;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/processing/orders")
public class ProcessingController {
    private final ProcessingApplicationService processing;

    public ProcessingController(ProcessingApplicationService processing) {
        this.processing = processing;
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
