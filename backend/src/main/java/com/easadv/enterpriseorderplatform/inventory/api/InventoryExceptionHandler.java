package com.easadv.enterpriseorderplatform.inventory.api;

import com.easadv.enterpriseorderplatform.inventory.domain.InsufficientAvailableStockException;
import com.easadv.enterpriseorderplatform.inventory.application.UnknownInventoryProductException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.net.URI;

@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = InventoryController.class)
public class InventoryExceptionHandler {
    @ExceptionHandler(UnknownInventoryProductException.class)
    ResponseEntity<ProblemDetail> notFound(UnknownInventoryProductException exception) {
        return problem(HttpStatus.NOT_FOUND, "inventory-product-not-found", exception.getMessage());
    }
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> invalid(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-inventory-request", exception.getMessage());
    }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-inventory-request",
                "Inventory request contains missing or invalid fields");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ProblemDetail> unreadable(HttpMessageNotReadableException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-inventory-request",
                "Inventory request contains malformed JSON or an unsupported value");
    }
    @ExceptionHandler(InsufficientAvailableStockException.class)
    ResponseEntity<ProblemDetail> insufficient(InsufficientAvailableStockException exception) {
        return problem(HttpStatus.CONFLICT, "insufficient-stock", exception.getMessage());
    }
    @ExceptionHandler(ArithmeticException.class)
    ResponseEntity<ProblemDetail> overflow(ArithmeticException exception) {
        return problem(HttpStatus.CONFLICT, "stock-quantity-overflow", "Stock quantity exceeds the supported range");
    }
    @ExceptionHandler(IllegalStateException.class)
    ResponseEntity<ProblemDetail> conflict(IllegalStateException exception) {
        return problem(HttpStatus.CONFLICT, "inventory-conflict", exception.getMessage());
    }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrity(DataIntegrityViolationException exception) {
        return problem(HttpStatus.CONFLICT, "inventory-conflict",
                "Inventory operation conflicts with an existing stock or reservation record");
    }
    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setType(URI.create("https://errors.enterprise-order-platform.invalid/" + code));
        body.setTitle(status.getReasonPhrase());
        body.setProperty("code", code);
        return ResponseEntity.status(status).body(body);
    }
}
