package com.checkout.payment.gateway.metrics;

import static com.checkout.payment.gateway.TestConstants.PAYMENTS_METRIC;
import static com.checkout.payment.gateway.TestConstants.REPLAYED_METRIC;
import static com.checkout.payment.gateway.TestConstants.STATUS_TAG;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.enums.PaymentStatus;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentMetricsTest {

  @Mock
  private MeterRegistry meterRegistry;
  @Mock
  private Counter counter;
  @InjectMocks
  private PaymentMetrics paymentMetrics;

  @ParameterizedTest
  @EnumSource(PaymentStatus.class)
  void countsPaymentsByStatus(PaymentStatus status) {
    when(meterRegistry.counter(PAYMENTS_METRIC, STATUS_TAG, status.getName())).thenReturn(counter);

    paymentMetrics.countPayment(status);

    verify(counter).increment();
  }

  @Test
  void countsReplayedPayments() {
    when(meterRegistry.counter(REPLAYED_METRIC)).thenReturn(counter);

    paymentMetrics.countReplay();

    verify(counter).increment();
  }
}
