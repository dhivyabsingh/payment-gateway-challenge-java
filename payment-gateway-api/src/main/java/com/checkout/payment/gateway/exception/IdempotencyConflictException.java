package com.checkout.payment.gateway.exception;

public class IdempotencyConflictException extends RuntimeException {

  public IdempotencyConflictException(String idempotencyKey) {
    super("A request with idempotency key " + idempotencyKey + " is already in progress");
  }
}
