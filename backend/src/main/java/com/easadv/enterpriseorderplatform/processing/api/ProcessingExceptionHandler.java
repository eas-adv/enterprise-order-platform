package com.easadv.enterpriseorderplatform.processing.api;

import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStartException;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingStartNotFoundException;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingCompleteException;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderProcessingCompleteNotFoundException;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderCompletionOwnershipException;
import com.easadv.enterpriseorderplatform.orders.application.contract.OrderCompletionIdentityException;
import com.easadv.enterpriseorderplatform.processing.application.FulfillmentCompletionNotFoundException;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservationConsumeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = ProcessingController.class)
public class ProcessingExceptionHandler {
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentNotValidException.class,
            HttpMessageNotReadableException.class})
    ResponseEntity<ProblemDetail> invalid(Exception exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "The fulfillment completion request is invalid");
        problem.setTitle(HttpStatus.BAD_REQUEST.getReasonPhrase());
        problem.setProperty("code", "invalid-processing-request");
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler({OrderProcessingCompleteException.class, OrderInventoryReservationConsumeException.class})
    ResponseEntity<ProblemDetail> completionConflict(RuntimeException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Order cannot be completed in its current state or its reservation is unavailable");
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setProperty("code", "processing-completion-conflict");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }

    @ExceptionHandler(OrderProcessingCompleteNotFoundException.class)
    ResponseEntity<ProblemDetail> completionMissing(OrderProcessingCompleteNotFoundException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Order was not found");
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setProperty("code", "order-not-found");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(OrderCompletionIdentityException.class)
    ResponseEntity<ProblemDetail> identityDenied(OrderCompletionIdentityException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "Authenticated customer identity is not linked to an active customer");
        problem.setTitle(HttpStatus.FORBIDDEN.getReasonPhrase());
        problem.setProperty("code", "customer-identity-unmapped");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @ExceptionHandler({OrderCompletionOwnershipException.class, FulfillmentCompletionNotFoundException.class})
    ResponseEntity<ProblemDetail> completionEvidenceMissing(RuntimeException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "Fulfillment completion was not found");
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setProperty("code", "fulfillment-completion-not-found");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(OrderProcessingStartNotFoundException.class)
    ResponseEntity<ProblemDetail> missing(OrderProcessingStartNotFoundException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Order was not found");
        problem.setTitle(HttpStatus.NOT_FOUND.getReasonPhrase());
        problem.setProperty("code", "order-not-found");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(OrderProcessingStartException.class)
    ResponseEntity<ProblemDetail> conflict(OrderProcessingStartException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Order cannot start processing in its current state");
        problem.setTitle(HttpStatus.CONFLICT.getReasonPhrase());
        problem.setProperty("code", "processing-start-conflict");
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }
}
