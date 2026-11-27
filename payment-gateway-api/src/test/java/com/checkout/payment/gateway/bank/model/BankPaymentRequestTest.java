package com.checkout.payment.gateway.bank.model;

import static com.checkout.payment.gateway.TestConstants.AMOUNT;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZED_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.BANK_EXPIRY_DATE;
import static com.checkout.payment.gateway.TestConstants.CURRENCY;
import static com.checkout.payment.gateway.TestConstants.CVV;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_MONTH;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_YEAR;
import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.model.PaymentRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.skyscreamer.jsonassert.JSONAssert;

class BankPaymentRequestTest {

  private PaymentRequest request;

  @BeforeEach
  void setUp() {
    request = PaymentRequest.builder()
        .cardNumber(AUTHORIZED_CARD_NUMBER)
        .expiryMonth(EXPIRY_MONTH)
        .expiryYear(EXPIRY_YEAR)
        .currency(CURRENCY)
        .amount(AMOUNT)
        .cvv(CVV)
        .build();
  }

  @Test
  void fromFormatsExpiryDateForTheBank() {
    BankPaymentRequest bankRequest = BankPaymentRequest.from(request);

    assertThat(bankRequest.cardNumber()).isEqualTo(AUTHORIZED_CARD_NUMBER);
    assertThat(bankRequest.expiryDate()).isEqualTo(BANK_EXPIRY_DATE);
    assertThat(bankRequest.currency()).isEqualTo(CURRENCY);
    assertThat(bankRequest.amount()).isEqualTo(AMOUNT);
    assertThat(bankRequest.cvv()).isEqualTo(CVV);
  }

  @Test
  void serialisesToTheBankContract() throws Exception {
    String json = new ObjectMapper().writeValueAsString(BankPaymentRequest.from(request));

    JSONAssert.assertEquals("""
        {"card_number":"%s","expiry_date":"%s","currency":"%s","amount":%d,"cvv":"%s"}
        """.formatted(AUTHORIZED_CARD_NUMBER, BANK_EXPIRY_DATE, CURRENCY, AMOUNT, CVV),
        json, true);
  }
}
