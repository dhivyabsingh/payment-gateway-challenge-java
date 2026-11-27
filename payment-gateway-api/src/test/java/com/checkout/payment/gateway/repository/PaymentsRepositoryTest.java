package com.checkout.payment.gateway.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.model.PaymentResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PaymentsRepositoryTest {

  private final PaymentsRepository repository = new PaymentsRepository();

  private static PaymentResponse payment() {
    return PaymentResponse.builder().id(UUID.randomUUID()).build();
  }

  @Test
  void returnsAddedPaymentById() {
    PaymentResponse payment = payment();

    repository.add(payment);

    assertThat(repository.get(payment.getId())).contains(payment);
  }

  @Test
  void returnsEmptyForUnknownId() {
    assertThat(repository.get(UUID.randomUUID())).isEmpty();
  }

  @Test
  void returnsEachPaymentByItsOwnId() {
    PaymentResponse first = payment();
    PaymentResponse second = payment();

    repository.add(first);
    repository.add(second);

    assertThat(repository.get(first.getId())).contains(first);
    assertThat(repository.get(second.getId())).contains(second);
  }
}
