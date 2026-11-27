package com.checkout.payment.gateway.exception;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.metrics.PaymentMetrics;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@Slf4j
@ControllerAdvice
public class CommonExceptionHandler {

  private final PaymentMetrics paymentMetrics;

  public CommonExceptionHandler(PaymentMetrics paymentMetrics) {
    this.paymentMetrics = paymentMetrics;
  }

  @ExceptionHandler(PaymentNotFoundException.class)
  public ResponseEntity<ErrorResponse> handlePaymentNotFound(PaymentNotFoundException ex) {
    log.info(ex.getMessage());
    return new ResponseEntity<>(new ErrorResponse("Payment not found"), HttpStatus.NOT_FOUND);
  }

  @ExceptionHandler(MethodArgumentTypeMismatchException.class)
  public ResponseEntity<ErrorResponse> handleInvalidId(MethodArgumentTypeMismatchException ex) {
    log.info("Invalid payment id: {}", ex.getValue());
    return new ResponseEntity<>(new ErrorResponse("Invalid payment id"), HttpStatus.BAD_REQUEST);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<RejectedPaymentResponse> handleInvalidRequest(
      MethodArgumentNotValidException ex) {
    List<String> errors = ex.getBindingResult().getAllErrors().stream()
        .map(ObjectError::getDefaultMessage)
        .sorted()
        .toList();
    log.info("Rejected payment request: {}", errors);
    paymentMetrics.countPayment(PaymentStatus.REJECTED);
    return ResponseEntity.badRequest().body(new RejectedPaymentResponse(errors));
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<RejectedPaymentResponse> handleUnreadableRequest(
      HttpMessageNotReadableException ex) {
    log.info("Rejected unreadable payment request");
    paymentMetrics.countPayment(PaymentStatus.REJECTED);
    return ResponseEntity.badRequest()
        .body(new RejectedPaymentResponse(List.of("request body is missing or malformed")));
  }

  @ExceptionHandler(InvalidIdempotencyKeyException.class)
  public ResponseEntity<RejectedPaymentResponse> handleInvalidIdempotencyKey(
      InvalidIdempotencyKeyException ex) {
    log.info("Rejected payment request: {}", ex.getMessage());
    paymentMetrics.countPayment(PaymentStatus.REJECTED);
    return ResponseEntity.badRequest().body(new RejectedPaymentResponse(List.of(ex.getMessage())));
  }

  @ExceptionHandler(IdempotencyConflictException.class)
  public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
    log.info(ex.getMessage());
    return new ResponseEntity<>(
        new ErrorResponse("A request with this idempotency key is already in progress"),
        HttpStatus.CONFLICT);
  }

  @ExceptionHandler(BankUnavailableException.class)
  public ResponseEntity<ErrorResponse> handleBankUnavailable(BankUnavailableException ex) {
    log.error("Acquiring bank is unavailable", ex);
    return new ResponseEntity<>(new ErrorResponse("Acquiring bank is unavailable"),
        HttpStatus.SERVICE_UNAVAILABLE);
  }
}
