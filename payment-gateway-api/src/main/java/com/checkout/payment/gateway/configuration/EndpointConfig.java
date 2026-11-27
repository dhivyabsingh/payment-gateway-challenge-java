package com.checkout.payment.gateway.configuration;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

// Validated at startup, so a missing bank URL stops the app instead of failing on the first payment.
@Validated
@ConfigurationProperties(prefix = "endpoints.bank")
public record EndpointConfig(@NotBlank String baseUrl, @NotBlank String payments) {

  public String paymentsUrl() {
    return baseUrl + payments;
  }
}
