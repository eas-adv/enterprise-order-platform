package com.easadv.enterpriseorderplatform.customers.api;
import com.easadv.enterpriseorderplatform.customers.application.*;
import com.easadv.enterpriseorderplatform.customers.domain.CustomerLifecycleConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import java.net.URI;
@RestControllerAdvice(assignableTypes = {CustomerController.class, AdminCustomerController.class})
public class CustomerExceptionHandler {
 @ExceptionHandler(IllegalArgumentException.class)
 ResponseEntity<ProblemDetail> invalid(IllegalArgumentException e) { return problem(HttpStatus.BAD_REQUEST,"invalid-customer-request",e.getMessage()); }
 @ExceptionHandler(MethodArgumentNotValidException.class)
 ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException e) {
  boolean decision = e.getParameter().getParameterType().equals(CustomerDecisionRequest.class);
  return problem(HttpStatus.BAD_REQUEST, decision ? "invalid-customer-decision" : "invalid-customer-request",
   decision ? "Customer decision reason must contain 1 to 500 characters" : "Customer request contains missing or invalid fields");
 }
 @ExceptionHandler(CustomerOnboardingAlreadyCompletedException.class)
 ResponseEntity<ProblemDetail> onboardingCompleted(CustomerOnboardingAlreadyCompletedException e) {
  return problem(HttpStatus.CONFLICT,"customer-onboarding-already-completed",
   "Customer onboarding has already been completed; retrieve the current onboarding state");
 }
 @ExceptionHandler(CustomerLifecycleConflictException.class)
 ResponseEntity<ProblemDetail> lifecycleConflict(CustomerLifecycleConflictException e) {
  return problem(HttpStatus.CONFLICT,"customer-lifecycle-conflict",e.getMessage());
 }
 @ExceptionHandler(CustomerNotEligibleException.class)
 ResponseEntity<ProblemDetail> ineligible(CustomerNotEligibleException e) {
  return problem(HttpStatus.CONFLICT,"customer-not-eligible",e.getMessage());
 }
 @ExceptionHandler(CustomerNotFoundException.class)
 ResponseEntity<ProblemDetail> missing(CustomerNotFoundException e) { return problem(HttpStatus.NOT_FOUND,"customer-not-found",e.getMessage()); }
 @ExceptionHandler(UnmappedCustomerIdentityException.class)
 ResponseEntity<ProblemDetail> unmapped(UnmappedCustomerIdentityException e) { return problem(HttpStatus.FORBIDDEN,"unmapped-customer-identity",e.getMessage()); }
 @ExceptionHandler(DataIntegrityViolationException.class)
 ResponseEntity<ProblemDetail> conflict(DataIntegrityViolationException e) {
  return problem(HttpStatus.CONFLICT,"customer-conflict","A customer tax identifier or identity link already exists");
 }
 private ResponseEntity<ProblemDetail> problem(HttpStatus status,String code,String detail) {
  ProblemDetail body=ProblemDetail.forStatusAndDetail(status,detail);
  body.setType(URI.create("https://errors.enterprise-order-platform.invalid/"+code));
  body.setTitle(status.getReasonPhrase());body.setProperty("code",code);
  return ResponseEntity.status(status).body(body);
 }
}
