package com.checkout.payment.gateway.service;

import com.checkout.payment.gateway.bank.BankClientOperations;
import com.checkout.payment.gateway.bank.model.BankPaymentRequest;
import com.checkout.payment.gateway.bank.model.BankPaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.IdempotencyConflictException;
import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.metrics.PaymentMetrics;
import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.model.ProcessedPayment;
import com.checkout.payment.gateway.repository.IdempotencyRepository;
import com.checkout.payment.gateway.repository.IdempotencyRepository.Reservation;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class PaymentGatewayService {

  private static final Logger LOG = LoggerFactory.getLogger(PaymentGatewayService.class);
  private static final int LAST_FOUR = 4;

  private final PaymentsRepository paymentsRepository;
  private final BankClientOperations bankClientOperations;
  private final PaymentMetrics paymentMetrics;
  private final IdempotencyRepository idempotencyRepository;

  public PaymentGatewayService(PaymentsRepository paymentsRepository,
      BankClientOperations bankClientOperations, PaymentMetrics paymentMetrics,
      IdempotencyRepository idempotencyRepository) {
    this.paymentsRepository = paymentsRepository;
    this.bankClientOperations = bankClientOperations;
    this.paymentMetrics = paymentMetrics;
    this.idempotencyRepository = idempotencyRepository;
  }

  public PaymentResponse getPaymentById(UUID id) {
    LOG.debug("Requesting payment with ID {}", id);
    return paymentsRepository.get(id).orElseThrow(() -> new PaymentNotFoundException(id));
  }

  /** The request must already be valid: the controller validates it with {@code @Valid}. */
  public PaymentResponse processPayment(PaymentRequest request) {
    BankPaymentResponse bankResponse =
        bankClientOperations.process(BankPaymentRequest.from(request));

    PaymentResponse payment = PaymentResponse.builder()
        .id(UUID.randomUUID())
        .status(getPaymentStatus(bankResponse))
        .cardNumberLastFour(lastFour(request.getCardNumber()))
        .expiryMonth(request.getExpiryMonth())
        .expiryYear(request.getExpiryYear())
        .currency(request.getCurrency())
        .amount(request.getAmount())
        .build();

    paymentsRepository.add(payment);
    paymentMetrics.countPayment(payment.getStatus());
    LOG.info("Processed payment {} with status {}", payment.getId(), payment.getStatus());
    return payment;
  }

  /**
   * Processes the payment once per idempotency key. A retry with a used key gets the stored
   * payment back without the bank being called, whatever its body says. If processing fails the
   * key is freed, so the client can retry with it.
   *
   * @throws IdempotencyConflictException if a request with this key is still being processed
   */
  public ProcessedPayment processPayment(PaymentRequest request, String idempotencyKey) {
    Reservation reservation = idempotencyRepository.reserve(idempotencyKey);
    switch (reservation.state()) {
      case COMPLETED:
        return replay(reservation.paymentId(), idempotencyKey);
      case IN_PROGRESS:
        throw new IdempotencyConflictException(idempotencyKey);
      default:
        break;
    }

    PaymentResponse payment;
    try {
      payment = processPayment(request);
    } catch (RuntimeException e) {
      idempotencyRepository.release(idempotencyKey);
      throw e;
    }
    idempotencyRepository.complete(idempotencyKey, payment.getId());
    return new ProcessedPayment(payment, false);
  }

  private ProcessedPayment replay(UUID paymentId, String idempotencyKey) {
    // Payments are never removed, so a completed key always points at a stored payment
    PaymentResponse payment = paymentsRepository.get(paymentId).orElseThrow(
        () -> new IllegalStateException("Payment " + paymentId + " for idempotency key "
            + idempotencyKey + " is missing"));
    paymentMetrics.countReplay();
    LOG.info("Replayed payment {} for idempotency key {}", paymentId, idempotencyKey);
    return new ProcessedPayment(payment, true);
  }

  private static PaymentStatus getPaymentStatus(BankPaymentResponse bankResponse) {
    return bankResponse.authorized() ? PaymentStatus.AUTHORIZED : PaymentStatus.DECLINED;
  }

  private static String lastFour(String cardNumber) {
    return cardNumber.substring(cardNumber.length() - LAST_FOUR);
  }
}
