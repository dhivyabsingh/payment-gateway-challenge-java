package com.checkout.payment.gateway.model;

/**
 * A payment returned for a request with an idempotency key.
 *
 * @param payment the payment
 * @param replayed true if the key had already been used and this is the stored payment
 */
public record ProcessedPayment(PaymentResponse payment, boolean replayed) {
}
