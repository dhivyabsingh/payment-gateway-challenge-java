package com.checkout.payment.gateway.model;

import com.checkout.payment.gateway.validation.ExpiryInFuture;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@ExpiryInFuture
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentRequest implements Serializable {

  @NotBlank(message = "card_number is required")
  @Pattern(regexp = "\\d{14,19}", message = "card_number must be 14-19 numeric characters")
  @JsonProperty("card_number")
  private String cardNumber;

  @NotNull(message = "expiry_month is required")
  @Min(value = 1, message = "expiry_month must be between 1 and 12")
  @Max(value = 12, message = "expiry_month must be between 1 and 12")
  @JsonProperty("expiry_month")
  private Integer expiryMonth;

  @NotNull(message = "expiry_year is required")
  @JsonProperty("expiry_year")
  private Integer expiryYear;

  @NotBlank(message = "currency is required")
  @Pattern(regexp = "EUR|GBP|USD", message = "currency must be one of EUR, GBP, USD")
  private String currency;

  @NotNull(message = "amount is required")
  private Integer amount;

  @NotBlank(message = "cvv is required")
  @Pattern(regexp = "\\d{3,4}", message = "cvv must be 3-4 numeric characters")
  private String cvv;
}
