package com.checkout.payment.gateway.metrics;

import com.checkout.payment.gateway.enums.PaymentStatus;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class PaymentMetrics {

  private final MeterRegistry meterRegistry;

  public PaymentMetrics(MeterRegistry meterRegistry) {
    this.meterRegistry = meterRegistry;
  }

  public void countPayment(PaymentStatus status) {
    meterRegistry.counter("payments", "status", status.getName()).increment();
  }

  /** A retry with a used idempotency key, answered from the store without calling the bank. */
  public void countReplay() {
    meterRegistry.counter("payments.idempotent.replayed").increment();
  }
}
