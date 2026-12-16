package com.easadv.enterpriseorderplatform.processing.api;

import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStartException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ProcessingController.class)
public class ProcessingExceptionHandler {
    @ExceptionHandler(OrderProcessingStartException.class)
    ResponseEntity<ProblemDetail> conflict(OrderProcessingStartException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Order cannot start processing in its current state");
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setProperty("code", "processing-start-conflict");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }
}
