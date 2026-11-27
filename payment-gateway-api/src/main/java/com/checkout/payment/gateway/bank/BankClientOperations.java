package com.checkout.payment.gateway.bank;

import com.checkout.payment.gateway.bank.model.BankPaymentRequest;
import com.checkout.payment.gateway.bank.model.BankPaymentResponse;
import com.checkout.payment.gateway.configuration.EndpointConfig;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Component
public class BankClientOperations {

  private static final Logger LOG = LoggerFactory.getLogger(BankClientOperations.class);

  private final RestTemplate restTemplate;
  private final EndpointConfig endpointConfig;
  private final Counter unavailableCounter;

  public BankClientOperations(RestTemplate restTemplate, EndpointConfig endpointConfig,
      MeterRegistry meterRegistry) {
    this.restTemplate = restTemplate;
    this.endpointConfig = endpointConfig;
    this.unavailableCounter = meterRegistry.counter("bank.unavailable");
  }

  public BankPaymentResponse process(BankPaymentRequest request) {
    BankPaymentResponse response;
    try {
      response = restTemplate.postForObject(endpointConfig.paymentsUrl(), request,
          BankPaymentResponse.class);
    } catch (RestClientException e) {
      LOG.warn("Acquiring bank call failed", e);
      unavailableCounter.increment();
      throw new BankUnavailableException("Acquiring bank call failed", e);
    }
    if (response == null) {
      LOG.warn("Acquiring bank returned no body");
      unavailableCounter.increment();
      throw new BankUnavailableException("Acquiring bank returned no body");
    }
    return response;
  }
}
