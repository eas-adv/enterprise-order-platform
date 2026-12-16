package com.easadv.enterpriseorderplatform.processing.application;

import com.easadv.enterpriseorderplatform.audit.application.AuditEvent;
import com.easadv.enterpriseorderplatform.audit.application.AuditRecorder;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStart;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class ProcessingApplicationService {
    private final OrderProcessingStart orders;
    private final AuditRecorder audit;

    public ProcessingApplicationService(OrderProcessingStart orders, AuditRecorder audit) {
        this.orders = orders;
        this.audit = audit;
    }

    @Transactional
    public void start(UUID orderId, String actorIssuer, String actorSubject) {
        Instant startedAt = Instant.now();
        orders.startProcessing(orderId, actorIssuer, actorSubject, startedAt);
        audit.record(new AuditEvent(actorIssuer, actorSubject, "ORDER_PROCESSING_STARTED",
                "ORDER", orderId, startedAt, "transition=CONFIRMED->PROCESSING"));
    }
}
