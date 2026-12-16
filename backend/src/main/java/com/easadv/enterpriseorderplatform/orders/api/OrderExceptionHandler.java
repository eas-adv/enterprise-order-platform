package com.easadv.enterpriseorderplatform.orders.api;

import com.easadv.enterpriseorderplatform.orders.application.OrderIdempotencyConflictException;
import com.easadv.enterpriseorderplatform.orders.application.OrderNotFoundException;
import com.easadv.enterpriseorderplatform.orders.application.OrderPlacementException;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryConflictException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = OrdersController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class OrderExceptionHandler {
    @ExceptionHandler(OrderPlacementException.class)
    ResponseEntity<ProblemDetail> invalid(OrderPlacementException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-order-request", exception.getMessage());
    }
    @ExceptionHandler(OrderIdempotencyConflictException.class)
    ResponseEntity<ProblemDetail> conflict(OrderIdempotencyConflictException exception) {
        return problem(HttpStatus.CONFLICT, "idempotency-conflict", exception.getMessage());
    }
    @ExceptionHandler(OrderInventoryConflictException.class)
    ResponseEntity<ProblemDetail> inventory(OrderInventoryConflictException exception) {
        return problem(HttpStatus.CONFLICT, "inventory-conflict", "Requested quantities cannot be reserved");
    }
    @ExceptionHandler(OrderNotFoundException.class)
    ResponseEntity<ProblemDetail> missing(OrderNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "order-not-found", "Order was not found");
    }
    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setTitle(status.getReasonPhrase());
        body.setProperty("code", code);
        return ResponseEntity.status(status).body(body);
    }
}
