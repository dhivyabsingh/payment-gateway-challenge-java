package com.checkout.payment.gateway.service;

import static com.checkout.payment.gateway.TestConstants.AMOUNT;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZATION_CODE;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZED_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZED_LAST_FOUR;
import static com.checkout.payment.gateway.TestConstants.BANK_EXPIRY_DATE;
import static com.checkout.payment.gateway.TestConstants.BANK_UNAVAILABLE_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.CURRENCY;
import static com.checkout.payment.gateway.TestConstants.CVV;
import static com.checkout.payment.gateway.TestConstants.DECLINED_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_MONTH;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_YEAR;
import static com.checkout.payment.gateway.TestConstants.FIXED_CLOCK;
import static com.checkout.payment.gateway.TestConstants.IDEMPOTENCY_KEY;
import static com.checkout.payment.gateway.TestConstants.LEADING_ZERO_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.LEADING_ZERO_LAST_FOUR;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.bank.BankClientOperations;
import com.checkout.payment.gateway.bank.model.BankPaymentRequest;
import com.checkout.payment.gateway.bank.model.BankPaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.exception.IdempotencyConflictException;
import com.checkout.payment.gateway.exception.PaymentNotFoundException;
import com.checkout.payment.gateway.metrics.PaymentMetrics;
import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.model.ProcessedPayment;
import com.checkout.payment.gateway.repository.IdempotencyRepository;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentGatewayServiceTest {

  @Mock
  private PaymentsRepository paymentsRepository;
  @Mock
  private BankClientOperations bankClientOperations;
  @Mock
  private PaymentMetrics paymentMetrics;
  // The real repository, so reserving, completing and releasing keys behaves as in production
  @Spy
  private IdempotencyRepository idempotencyRepository = new IdempotencyRepository(FIXED_CLOCK);
  @InjectMocks
  private PaymentGatewayService service;

  private static PaymentRequest request(String cardNumber) {
    return PaymentRequest.builder()
        .cardNumber(cardNumber)
        .expiryMonth(EXPIRY_MONTH)
        .expiryYear(EXPIRY_YEAR)
        .currency(CURRENCY)
        .amount(AMOUNT)
        .cvv(CVV)
        .build();
  }

  @Test
  void authorizedPaymentIsStoredCountedAndReturned() {
    PaymentRequest request = request(AUTHORIZED_CARD_NUMBER);
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    PaymentResponse payment = service.processPayment(request);

    assertThat(payment.getId()).isNotNull();
    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
    assertThat(payment.getCardNumberLastFour()).isEqualTo(AUTHORIZED_LAST_FOUR);
    assertThat(payment.getExpiryMonth()).isEqualTo(EXPIRY_MONTH);
    assertThat(payment.getExpiryYear()).isEqualTo(EXPIRY_YEAR);
    assertThat(payment.getCurrency()).isEqualTo(CURRENCY);
    assertThat(payment.getAmount()).isEqualTo(AMOUNT);
    verify(paymentsRepository).add(payment);
    verify(paymentMetrics).countPayment(PaymentStatus.AUTHORIZED);
  }

  @Test
  void declinedPaymentIsStoredCountedAndReturned() {
    PaymentRequest request = request(DECLINED_CARD_NUMBER);
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(false, ""));

    PaymentResponse payment = service.processPayment(request);

    assertThat(payment.getStatus()).isEqualTo(PaymentStatus.DECLINED);
    verify(paymentsRepository).add(payment);
    verify(paymentMetrics).countPayment(PaymentStatus.DECLINED);
  }

  @Test
  void sendsTheFullCardDetailsToTheBank() {
    PaymentRequest request = request(AUTHORIZED_CARD_NUMBER);
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));
    ArgumentCaptor<BankPaymentRequest> sentToBank = ArgumentCaptor.forClass(BankPaymentRequest.class);

    service.processPayment(request);

    verify(bankClientOperations).process(sentToBank.capture());
    assertThat(sentToBank.getValue())
        .isEqualTo(new BankPaymentRequest(AUTHORIZED_CARD_NUMBER, BANK_EXPIRY_DATE, CURRENCY, AMOUNT, CVV));
  }

  @Test
  void bankUnavailablePropagatesAndNothingIsStoredOrCounted() {
    PaymentRequest request = request(BANK_UNAVAILABLE_CARD_NUMBER);
    BankUnavailableException failure = new BankUnavailableException("down");
    when(bankClientOperations.process(any())).thenThrow(failure);

    assertThatThrownBy(() -> service.processPayment(request)).isSameAs(failure);
    verifyNoInteractions(paymentsRepository, paymentMetrics);
  }

  @Test
  void lastFourKeepsLeadingZero() {
    PaymentRequest request = request(LEADING_ZERO_CARD_NUMBER);
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    PaymentResponse payment = service.processPayment(request);

    assertThat(payment.getCardNumberLastFour()).isEqualTo(LEADING_ZERO_LAST_FOUR);
  }

  @Test
  void returnsStoredPaymentById() {
    PaymentResponse payment = PaymentResponse.builder().id(UUID.randomUUID()).build();
    when(paymentsRepository.get(payment.getId())).thenReturn(Optional.of(payment));

    assertThat(service.getPaymentById(payment.getId())).isSameAs(payment);
  }

  @Test
  void throwsPaymentNotFoundForUnknownId() {
    UUID id = UUID.randomUUID();
    when(paymentsRepository.get(id)).thenReturn(Optional.empty());

    assertThatThrownBy(() -> service.getPaymentById(id))
        .isInstanceOf(PaymentNotFoundException.class)
        .hasMessageContaining(id.toString());
  }

  @Test
  void firstRequestWithAKeyIsProcessedAndNotAReplay() {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    ProcessedPayment result = service.processPayment(request(AUTHORIZED_CARD_NUMBER), IDEMPOTENCY_KEY);

    assertThat(result.replayed()).isFalse();
    assertThat(result.payment().getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
    verify(paymentsRepository).add(result.payment());
    verify(paymentMetrics).countPayment(PaymentStatus.AUTHORIZED);
    verify(paymentMetrics, never()).countReplay();
  }

  @Test
  void retryWithTheSameKeyReplaysThePaymentWithoutCallingTheBank() {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));
    PaymentResponse original =
        service.processPayment(request(AUTHORIZED_CARD_NUMBER), IDEMPOTENCY_KEY).payment();
    when(paymentsRepository.get(original.getId())).thenReturn(Optional.of(original));

    ProcessedPayment retry = service.processPayment(request(AUTHORIZED_CARD_NUMBER), IDEMPOTENCY_KEY);

    assertThat(retry.replayed()).isTrue();
    assertThat(retry.payment()).isSameAs(original);
    verify(bankClientOperations, times(1)).process(any());
    verify(paymentsRepository, times(1)).add(any());
    verify(paymentMetrics, times(1)).countPayment(PaymentStatus.AUTHORIZED);
    verify(paymentMetrics).countReplay();
  }

  @Test
  void retryWithTheSameKeyReplaysTheOriginalPaymentEvenIfTheBodyDiffers() {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));
    PaymentResponse original =
        service.processPayment(request(AUTHORIZED_CARD_NUMBER), IDEMPOTENCY_KEY).payment();
    when(paymentsRepository.get(original.getId())).thenReturn(Optional.of(original));

    ProcessedPayment retry = service.processPayment(request(DECLINED_CARD_NUMBER), IDEMPOTENCY_KEY);

    assertThat(retry.payment()).isSameAs(original);
    verify(bankClientOperations, times(1)).process(any());
  }

  @Test
  void requestWithAKeyThatIsStillInProgressIsAConflict() {
    idempotencyRepository.reserve(IDEMPOTENCY_KEY);

    assertThatThrownBy(() -> service.processPayment(request(AUTHORIZED_CARD_NUMBER), IDEMPOTENCY_KEY))
        .isInstanceOf(IdempotencyConflictException.class);
    verifyNoInteractions(bankClientOperations, paymentsRepository, paymentMetrics);
  }

  @Test
  void bankFailureFreesTheKeySoARetryReachesTheBank() {
    BankUnavailableException failure = new BankUnavailableException("down");
    when(bankClientOperations.process(any()))
        .thenThrow(failure)
        .thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    assertThatThrownBy(() -> service.processPayment(request(AUTHORIZED_CARD_NUMBER), IDEMPOTENCY_KEY))
        .isSameAs(failure);
    ProcessedPayment retry = service.processPayment(request(AUTHORIZED_CARD_NUMBER), IDEMPOTENCY_KEY);

    assertThat(retry.replayed()).isFalse();
    assertThat(retry.payment().getStatus()).isEqualTo(PaymentStatus.AUTHORIZED);
    verify(bankClientOperations, times(2)).process(any());
  }
}
