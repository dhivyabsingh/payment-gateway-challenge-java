package com.checkout.payment.gateway.bank;

import static com.checkout.payment.gateway.TestConstants.AUTHORIZATION_CODE;
import static com.checkout.payment.gateway.TestConstants.BANK_BASE_URL;
import static com.checkout.payment.gateway.TestConstants.BANK_PAYMENTS_PATH;
import static com.checkout.payment.gateway.TestConstants.BANK_PAYMENTS_URL;
import static com.checkout.payment.gateway.TestConstants.BANK_PAYMENT_REQUEST;
import static com.checkout.payment.gateway.TestConstants.BANK_UNAVAILABLE_METRIC;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.checkout.payment.gateway.bank.model.BankPaymentRequest;
import com.checkout.payment.gateway.bank.model.BankPaymentResponse;
import com.checkout.payment.gateway.configuration.EndpointConfig;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@ExtendWith(MockitoExtension.class)
class BankClientOperationsTest {

  @Mock
  private RestTemplate restTemplate;
  @Mock
  private MeterRegistry meterRegistry;
  @Mock
  private Counter unavailableCounter;

  private BankClientOperations bankClientOperations;

  @BeforeEach
  void setUp() {
    // The constructor registers the counter, so stub it before creating the client
    when(meterRegistry.counter(BANK_UNAVAILABLE_METRIC)).thenReturn(unavailableCounter);
    EndpointConfig endpointConfig = new EndpointConfig(BANK_BASE_URL, BANK_PAYMENTS_PATH);
    bankClientOperations = new BankClientOperations(restTemplate, endpointConfig, meterRegistry);
  }

  @Test
  void returnsTheBankResponse() {
    BankPaymentResponse bankResponse = new BankPaymentResponse(true, AUTHORIZATION_CODE);
    when(restTemplate.postForObject(BANK_PAYMENTS_URL, BANK_PAYMENT_REQUEST, BankPaymentResponse.class))
        .thenReturn(bankResponse);

    assertThat(bankClientOperations.process(BANK_PAYMENT_REQUEST)).isSameAs(bankResponse);
    verifyNoInteractions(unavailableCounter);
  }

  static Stream<RestClientException> bankFailures() {
    return Stream.of(
        new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE),
        new HttpClientErrorException(HttpStatus.BAD_REQUEST),
        new ResourceAccessException("Connection refused"));
  }

  @ParameterizedTest
  @MethodSource("bankFailures")
  void throwsBankUnavailableAndCountsItWhenTheBankCallFails(RestClientException failure) {
    when(restTemplate.postForObject(BANK_PAYMENTS_URL, BANK_PAYMENT_REQUEST, BankPaymentResponse.class))
        .thenThrow(failure);

    assertThatThrownBy(() -> bankClientOperations.process(BANK_PAYMENT_REQUEST))
        .isInstanceOf(BankUnavailableException.class)
        .hasCause(failure);
    verify(unavailableCounter).increment();
  }

  @Test
  void throwsBankUnavailableAndCountsItWhenTheBankReturnsNoBody() {
    when(restTemplate.postForObject(BANK_PAYMENTS_URL, BANK_PAYMENT_REQUEST, BankPaymentResponse.class))
        .thenReturn(null);

    assertThatThrownBy(() -> bankClientOperations.process(BANK_PAYMENT_REQUEST))
        .isInstanceOf(BankUnavailableException.class);
    verify(unavailableCounter).increment();
  }
}
