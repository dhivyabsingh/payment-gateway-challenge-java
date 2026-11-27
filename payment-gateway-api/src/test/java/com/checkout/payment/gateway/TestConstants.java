package com.checkout.payment.gateway;

import com.checkout.payment.gateway.bank.model.BankPaymentRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

/** Test data shared by the unit tests. */
public final class TestConstants {

  // API
  public static final String PAYMENT_PATH = "/api/v1/payment";
  public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
  public static final String IDEMPOTENT_REPLAYED_HEADER = "Idempotent-Replayed";
  public static final String IDEMPOTENCY_KEY = "order-42-attempt";

  // Card numbers. The last digit decides the simulator's answer: odd authorizes, even declines
  // and 0 means the bank is unavailable.
  public static final String AUTHORIZED_CARD_NUMBER = "2222405343248877";
  public static final String AUTHORIZED_LAST_FOUR = "8877";
  public static final String DECLINED_CARD_NUMBER = "2222405343248878";
  public static final String DECLINED_LAST_FOUR = "8878";
  public static final String BANK_UNAVAILABLE_CARD_NUMBER = "2222405343248870";
  public static final String LEADING_ZERO_CARD_NUMBER = "2222405343240123";
  public static final String LEADING_ZERO_LAST_FOUR = "0123";

  // Other payment details
  public static final int EXPIRY_MONTH = 4;
  public static final int EXPIRY_YEAR = 2030;
  /** EXPIRY_MONTH and EXPIRY_YEAR in the bank's MM/yyyy format. */
  public static final String BANK_EXPIRY_DATE = "04/2030";
  public static final String CURRENCY = "GBP";
  public static final int AMOUNT = 100;
  public static final String CVV = "123";

  /** Always a year ahead, for tests that use the real clock. */
  public static final YearMonth FUTURE_EXPIRY = YearMonth.now().plusYears(1);

  /** Today is 15 November 2026. */
  public static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-11-15T10:00:00Z"), ZoneOffset.UTC);

  // Acquiring bank
  public static final String BANK_BASE_URL = "http://bank.test";
  public static final String BANK_PAYMENTS_PATH = "/payments";
  public static final String BANK_PAYMENTS_URL = BANK_BASE_URL + BANK_PAYMENTS_PATH;
  public static final String AUTHORIZATION_CODE = "abc";
  public static final BankPaymentRequest BANK_PAYMENT_REQUEST = new BankPaymentRequest(
      AUTHORIZED_CARD_NUMBER, BANK_EXPIRY_DATE, CURRENCY, AMOUNT, CVV);

  // Metrics
  public static final String PAYMENTS_METRIC = "payments";
  public static final String STATUS_TAG = "status";
  public static final String BANK_UNAVAILABLE_METRIC = "bank.unavailable";
  public static final String REPLAYED_METRIC = "payments.idempotent.replayed";

  private TestConstants() {
  }
}
