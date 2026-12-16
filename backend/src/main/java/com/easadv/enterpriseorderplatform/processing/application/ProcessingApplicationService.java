package com.easadv.enterpriseorderplatform.processing.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStart;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingComplete;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderCompletionOwnership;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservationConsume;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ProcessingApplicationService {
    private final OrderProcessingStart orders;
    private final OrderProcessingComplete orderCompletion;
    private final OrderCompletionOwnership ownership;
    private final OrderInventoryReservationConsume inventory;
    private final FulfillmentCompletionStore completions;
    private final AuditRecorder audit;

    public ProcessingApplicationService(OrderProcessingStart orders, OrderProcessingComplete orderCompletion,
                                         OrderCompletionOwnership ownership,
                                         OrderInventoryReservationConsume inventory,
                                         FulfillmentCompletionStore completions, AuditRecorder audit) {
        this.orders = orders;
        this.orderCompletion = orderCompletion;
        this.ownership = ownership;
        this.inventory = inventory;
        this.completions = completions;
        this.audit = audit;
    }

    @Transactional
    public void start(UUID orderId, String actorIssuer, String actorSubject) {
        Instant startedAt = Instant.now();
        orders.startProcessing(orderId, actorIssuer, actorSubject, startedAt);
        audit.record(new AuditEvent(actorIssuer, actorSubject, "ORDER_PROCESSING_STARTED",
                "ORDER", orderId, startedAt, "transition=CONFIRMED->PROCESSING"));
    }
    @Transactional
    public void complete(UUID orderId, String actorIssuer, String actorSubject, String rawProofReference) {
        String proofReference = rawProofReference == null || rawProofReference.isBlank()
                ? null : rawProofReference.trim();
        if (proofReference != null && proofReference.length() > 512) {
            throw new IllegalArgumentException("Proof reference cannot exceed 512 characters");
        }
        Instant completedAt = Instant.now();
        var fulfillmentMethod = orderCompletion.completeProcessing(orderId, completedAt);
        inventory.consumeOrderReservations(orderId);
        completions.insert(orderId, fulfillmentMethod, completedAt,
                actorIssuer, actorSubject, proofReference);
        audit.record(new AuditEvent(actorIssuer, actorSubject, "ORDER_COMPLETED",
                "ORDER", orderId, completedAt,
                "fulfillmentMethod=" + fulfillmentMethod
                        + (proofReference == null ? "" : ";proofReference=" + proofReference)));
    }

    @Transactional(readOnly = true)
    public FulfillmentCompletionData getCompletion(UUID orderId, String actorIssuer,
                                                   String actorSubject, boolean customerRole) {
        if (customerRole) ownership.assertCustomerOwnsOrder(orderId, actorIssuer, actorSubject);
        return completions.find(orderId).orElseThrow(FulfillmentCompletionNotFoundException::new);
    }

}
