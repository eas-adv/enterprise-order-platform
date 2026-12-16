package com.easadv.enterpriseorderplatform.orders.api;

import com.easadv.enterpriseorderplatform.orders.application.OrderIdempotencyConflictException;
import com.easadv.enterpriseorderplatform.orders.application.OrderNotFoundException;
import com.easadv.enterpriseorderplatform.orders.application.OrderPlacementException;
import com.easadv.enterpriseorderplatform.orders.application.OrderLifecycleConflictException;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryReservationReleaseException;
import com.easadv.enterpriseorderplatform.orders.application.OrderAccessDeniedException;
import com.easadv.enterpriseorderplatform.orders.application.OrderCancellationNotPermittedException;
import com.easadv.enterpriseorderplatform.inventory.application.contract.OrderInventoryConflictException;
import com.easadv.enterpriseorderplatform.customers.application.contract.OrderCustomerUnavailableException;
import com.easadv.enterpriseorderplatform.catalog.application.contract.OrderProductUnavailableException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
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
    @ExceptionHandler({OrderLifecycleConflictException.class, OrderInventoryReservationReleaseException.class})
    ResponseEntity<ProblemDetail> lifecycleConflict(RuntimeException exception) {
        return problem(HttpStatus.CONFLICT, "order-lifecycle-conflict",
                "Order cannot be cancelled in its current state or its reservation cannot be released");
    }
    @ExceptionHandler(OrderInventoryConflictException.class)
    ResponseEntity<ProblemDetail> inventory(OrderInventoryConflictException exception) {
        return problem(HttpStatus.CONFLICT, "inventory-conflict", "Requested quantities cannot be reserved");
    }
    @ExceptionHandler(OrderNotFoundException.class)
    ResponseEntity<ProblemDetail> missing(OrderNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "order-not-found", "Order was not found");
    }
    @ExceptionHandler(OrderCancellationNotPermittedException.class)
    ResponseEntity<ProblemDetail> cancellationDenied(OrderCancellationNotPermittedException exception) {
        return problem(HttpStatus.FORBIDDEN, "order-cancellation-not-permitted", exception.getMessage());
    }
    @ExceptionHandler(OrderAccessDeniedException.class)
    ResponseEntity<ProblemDetail> denied(OrderAccessDeniedException exception) {
        return problem(HttpStatus.FORBIDDEN, "customer-identity-unmapped", "Authenticated identity is not linked to an active customer");
    }
    @ExceptionHandler(OrderCustomerUnavailableException.class)
    ResponseEntity<ProblemDetail> customerUnavailable(OrderCustomerUnavailableException exception) {
        return problem(HttpStatus.FORBIDDEN, "customer-not-eligible", "Customer is not eligible to place orders");
    }
    @ExceptionHandler(OrderProductUnavailableException.class)
    ResponseEntity<ProblemDetail> productUnavailable(OrderProductUnavailableException exception) {
        return problem(HttpStatus.CONFLICT, "product-not-eligible", "One or more products are not eligible for ordering");
    }
    @ExceptionHandler(ArithmeticException.class)
    ResponseEntity<ProblemDetail> arithmetic(ArithmeticException exception) {
        return problem(HttpStatus.BAD_REQUEST, "order-total-out-of-range", "Order amounts exceed supported precision");
    }
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MissingRequestHeaderException.class})
    ResponseEntity<ProblemDetail> malformed(Exception exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-order-request", "The order request is malformed or incomplete");
    }
    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setTitle(status.getReasonPhrase());
        body.setProperty("code", code);
        return ResponseEntity.status(status).body(body);
    }
}
