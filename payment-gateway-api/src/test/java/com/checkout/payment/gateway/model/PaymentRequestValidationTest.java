package com.checkout.payment.gateway.model;

import static com.checkout.payment.gateway.TestConstants.AMOUNT;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZED_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.CURRENCY;
import static com.checkout.payment.gateway.TestConstants.CVV;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_MONTH;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_YEAR;
import static com.checkout.payment.gateway.TestConstants.FIXED_CLOCK;
import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.validation.ExpiryInFutureValidator;
import jakarta.validation.Configuration;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorFactory;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

// FIXED_CLOCK makes today 15 November 2026 for every test.
class PaymentRequestValidationTest {

  private static ValidatorFactory validatorFactory;
  private static Validator validator;

  private PaymentRequest request;

  // In the app Spring injects the Clock bean into ExpiryInFutureValidator. Here we do it by hand.
  @BeforeAll
  static void createValidator() {
    Configuration<?> configuration = Validation.byDefaultProvider().configure();
    ConstraintValidatorFactory defaults = configuration.getDefaultConstraintValidatorFactory();
    validatorFactory = configuration.constraintValidatorFactory(new ConstraintValidatorFactory() {
      @Override
      public <T extends ConstraintValidator<?, ?>> T getInstance(Class<T> key) {
        return key == ExpiryInFutureValidator.class
            ? key.cast(new ExpiryInFutureValidator(FIXED_CLOCK))
            : defaults.getInstance(key);
      }

      @Override
      public void releaseInstance(ConstraintValidator<?, ?> instance) {
        defaults.releaseInstance(instance);
      }
    }).buildValidatorFactory();
    validator = validatorFactory.getValidator();
  }

  @AfterAll
  static void closeValidator() {
    validatorFactory.close();
  }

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

  private List<String> errors(PaymentRequest request) {
    return validator.validate(request).stream().map(ConstraintViolation::getMessage).toList();
  }

  @Test
  void validRequestHasNoErrors() {
    assertThat(errors(request)).isEmpty();
  }

  @Test
  void returnsAllErrorsWhenEveryFieldIsMissing() {
    assertThat(errors(PaymentRequest.builder().build())).containsExactlyInAnyOrder(
        "card_number is required",
        "expiry_month is required",
        "expiry_year is required",
        "currency is required",
        "amount is required",
        "cvv is required");
  }

  // Card number

  @Test
  void cardNumberIsRequired() {
    request.setCardNumber(null);
    assertThat(errors(request)).containsExactly("card_number is required");
  }

  // A blank value also fails the format check, so both errors are returned.
  @ParameterizedTest
  @EmptySource
  @ValueSource(strings = " ")
  void blankCardNumberIsRequiredAndInvalid(String cardNumber) {
    request.setCardNumber(cardNumber);
    assertThat(errors(request)).containsExactlyInAnyOrder(
        "card_number is required", "card_number must be 14-19 numeric characters");
  }

  @ParameterizedTest
  @ValueSource(strings = {"12345678901234", "1234567890123456789"})
  void cardNumberCanBe14To19Digits(String cardNumber) {
    request.setCardNumber(cardNumber);
    assertThat(errors(request)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"1234567890123", "12345678901234567890", "2222-4053-4324-8877",
      "222240534324887a"})
  void cardNumberMustBe14To19Digits(String cardNumber) {
    request.setCardNumber(cardNumber);
    assertThat(errors(request)).containsExactly("card_number must be 14-19 numeric characters");
  }

  // Expiry month

  @Test
  void expiryMonthIsRequired() {
    request.setExpiryMonth(null);
    assertThat(errors(request)).containsExactly("expiry_month is required");
  }

  @ParameterizedTest
  @ValueSource(ints = {1, 12})
  void expiryMonthCanBe1To12(int month) {
    request.setExpiryMonth(month);
    assertThat(errors(request)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(ints = {-1, 0, 13})
  void expiryMonthMustBe1To12(int month) {
    request.setExpiryMonth(month);
    assertThat(errors(request)).containsExactly("expiry_month must be between 1 and 12");
  }

  // Expiry year and month together

  @Test
  void expiryYearIsRequired() {
    request.setExpiryYear(null);
    assertThat(errors(request)).containsExactly("expiry_year is required");
  }

  @ParameterizedTest(name = "{0}/{1}")
  @CsvSource({"12, 2026", "1, 2027", "10, 2027", "4, 2030"})
  void acceptsExpiryInTheFuture(int month, int year) {
    request.setExpiryMonth(month);
    request.setExpiryYear(year);
    assertThat(errors(request)).isEmpty();
  }

  @ParameterizedTest(name = "{0}/{1}")
  @CsvSource({"11, 2026", "10, 2026", "12, 2025", "1, 2020"})
  void rejectsExpiryThisMonthOrEarlier(int month, int year) {
    request.setExpiryMonth(month);
    request.setExpiryYear(year);
    assertThat(errors(request)).containsExactly("expiry date must be in the future");
  }

  @Test
  void handlesVeryLargeExpiryYear() {
    request.setExpiryYear(Integer.MAX_VALUE);
    assertThat(errors(request)).isEmpty();
  }

  @Test
  void doesNotCheckExpiryDateWhenMonthIsInvalid() {
    request.setExpiryMonth(13);
    request.setExpiryYear(2020);
    assertThat(errors(request)).containsExactly("expiry_month must be between 1 and 12");
  }

  // Currency

  @Test
  void currencyIsRequired() {
    request.setCurrency(null);
    assertThat(errors(request)).containsExactly("currency is required");
  }

  @ParameterizedTest
  @EmptySource
  void emptyCurrencyIsRequiredAndUnsupported(String currency) {
    request.setCurrency(currency);
    assertThat(errors(request)).containsExactlyInAnyOrder(
        "currency is required", "currency must be one of EUR, GBP, USD");
  }

  @ParameterizedTest
  @ValueSource(strings = {"GBP", "USD", "EUR"})
  void acceptsSupportedCurrencies(String currency) {
    request.setCurrency(currency);
    assertThat(errors(request)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"GB", "GBPP", "JPY", "gbp"})
  void rejectsUnsupportedCurrency(String currency) {
    request.setCurrency(currency);
    assertThat(errors(request)).containsExactly("currency must be one of EUR, GBP, USD");
  }

  // Amount

  @Test
  void amountIsRequired() {
    request.setAmount(null);
    assertThat(errors(request)).containsExactly("amount is required");
  }

  // CVV

  @ParameterizedTest
  @NullSource
  void cvvIsRequired(String cvv) {
    request.setCvv(cvv);
    assertThat(errors(request)).containsExactly("cvv is required");
  }

  @ParameterizedTest
  @EmptySource
  void emptyCvvIsRequiredAndInvalid(String cvv) {
    request.setCvv(cvv);
    assertThat(errors(request)).containsExactlyInAnyOrder(
        "cvv is required", "cvv must be 3-4 numeric characters");
  }

  @ParameterizedTest
  @ValueSource(strings = {"123", "1234", "012"})
  void cvvCanBe3Or4Digits(String cvv) {
    request.setCvv(cvv);
    assertThat(errors(request)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"12", "12345", "12a", "1 3"})
  void cvvMustBe3Or4Digits(String cvv) {
    request.setCvv(cvv);
    assertThat(errors(request)).containsExactly("cvv must be 3-4 numeric characters");
  }
}
