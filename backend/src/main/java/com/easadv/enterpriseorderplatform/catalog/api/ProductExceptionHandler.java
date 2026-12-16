package com.easadv.enterpriseorderplatform.catalog.api;

import com.easadv.enterpriseorderplatform.catalog.application.ProductNotEligibleException;
import com.easadv.enterpriseorderplatform.catalog.application.ProductNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@RestControllerAdvice(assignableTypes = ProductController.class)
public class ProductExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<ProblemDetail> invalid(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-product", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException exception) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-product-request",
                "Product request contains missing or invalid fields");
    }

    @ExceptionHandler(ProductNotFoundException.class)
    ResponseEntity<ProblemDetail> missing(ProductNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "product-not-found", exception.getMessage());
    }

    @ExceptionHandler(ProductNotEligibleException.class)
    ResponseEntity<ProblemDetail> ineligible(ProductNotEligibleException exception) {
        return problem(HttpStatus.CONFLICT, "product-not-eligible", exception.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> conflict(DataIntegrityViolationException exception) {
        return problem(HttpStatus.CONFLICT, "product-conflict",
                "A product with the normalized SKU already exists or violates a catalog constraint");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String detail) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setType(URI.create("https://errors.enterprise-order-platform.invalid/" + code));
        body.setTitle(status.getReasonPhrase());
        body.setProperty("code", code);
        return ResponseEntity.status(status).body(body);
    }
}
