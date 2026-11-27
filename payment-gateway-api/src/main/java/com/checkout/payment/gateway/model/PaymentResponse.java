package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.enums.PaymentStatus;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.UUID;
import lombok.Builder;
import lombok.Value;

// @Value makes it immutable and generates the getters, so stored payments can't be changed.
@Value
@Builder
public class PaymentResponse {
  UUID id;
  PaymentStatus status;
  @JsonProperty("card_number_last_four")
  String cardNumberLastFour;
  @JsonProperty("expiry_month")
  int expiryMonth;
  @JsonProperty("expiry_year")
  int expiryYear;
  String currency;
  int amount;
}
