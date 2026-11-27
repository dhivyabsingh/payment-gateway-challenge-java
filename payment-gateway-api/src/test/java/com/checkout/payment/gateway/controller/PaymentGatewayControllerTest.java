package com.checkout.payment.gateway.controller;


import static com.checkout.payment.gateway.TestConstants.AMOUNT;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZATION_CODE;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZED_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.AUTHORIZED_LAST_FOUR;
import static com.checkout.payment.gateway.TestConstants.BANK_UNAVAILABLE_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.CURRENCY;
import static com.checkout.payment.gateway.TestConstants.CVV;
import static com.checkout.payment.gateway.TestConstants.DECLINED_CARD_NUMBER;
import static com.checkout.payment.gateway.TestConstants.DECLINED_LAST_FOUR;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_MONTH;
import static com.checkout.payment.gateway.TestConstants.EXPIRY_YEAR;
import static com.checkout.payment.gateway.TestConstants.FUTURE_EXPIRY;
import static com.checkout.payment.gateway.TestConstants.IDEMPOTENCY_KEY_HEADER;
import static com.checkout.payment.gateway.TestConstants.IDEMPOTENT_REPLAYED_HEADER;
import static com.checkout.payment.gateway.TestConstants.LEADING_ZERO_LAST_FOUR;
import static com.checkout.payment.gateway.TestConstants.PAYMENT_PATH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.checkout.payment.gateway.bank.BankClientOperations;
import com.checkout.payment.gateway.bank.model.BankPaymentResponse;
import com.checkout.payment.gateway.enums.PaymentStatus;
import com.checkout.payment.gateway.exception.BankUnavailableException;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.repository.IdempotencyRepository;
import com.checkout.payment.gateway.repository.PaymentsRepository;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;


@SpringBootTest
@ActiveProfiles("local")
@AutoConfigureMockMvc
class PaymentGatewayControllerTest {

  @Autowired
  private MockMvc mvc;
  @Autowired
  PaymentsRepository paymentsRepository;
  @Autowired
  IdempotencyRepository idempotencyRepository;
  @MockBean
  BankClientOperations bankClientOperations;

  @Test
  void whenPaymentWithIdExistThenCorrectPaymentIsReturned() throws Exception {
    PaymentResponse payment = PaymentResponse.builder()
        .id(UUID.randomUUID())
        .amount(AMOUNT)
        .currency(CURRENCY)
        .status(PaymentStatus.AUTHORIZED)
        .expiryMonth(EXPIRY_MONTH)
        .expiryYear(EXPIRY_YEAR)
        .cardNumberLastFour(AUTHORIZED_LAST_FOUR)
        .build();

    paymentsRepository.add(payment);

    mvc.perform(MockMvcRequestBuilders.get(PAYMENT_PATH + "/" + payment.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value(payment.getStatus().getName()))
        .andExpect(jsonPath("$.card_number_last_four").value(payment.getCardNumberLastFour()))
        .andExpect(jsonPath("$.expiry_month").value(payment.getExpiryMonth()))
        .andExpect(jsonPath("$.expiry_year").value(payment.getExpiryYear()))
        .andExpect(jsonPath("$.currency").value(payment.getCurrency()))
        .andExpect(jsonPath("$.amount").value(payment.getAmount()));
  }

  private PaymentResponse storedPayment(PaymentStatus status, String lastFour) {
    PaymentResponse payment = PaymentResponse.builder()
        .id(UUID.randomUUID())
        .status(status)
        .cardNumberLastFour(lastFour)
        .expiryMonth(EXPIRY_MONTH)
        .expiryYear(EXPIRY_YEAR)
        .currency(CURRENCY)
        .amount(AMOUNT)
        .build();
    paymentsRepository.add(payment);
    return payment;
  }

  @Test
  void whenDeclinedPaymentExistsThenItIsReturned() throws Exception {
    PaymentResponse payment = storedPayment(PaymentStatus.DECLINED, DECLINED_LAST_FOUR);

    mvc.perform(MockMvcRequestBuilders.get(PAYMENT_PATH + "/" + payment.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void whenLastFourStartsWithZeroThenLeadingZeroIsKept() throws Exception {
    PaymentResponse payment = storedPayment(PaymentStatus.AUTHORIZED, LEADING_ZERO_LAST_FOUR);

    mvc.perform(MockMvcRequestBuilders.get(PAYMENT_PATH + "/" + payment.getId()))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.card_number_last_four").value(LEADING_ZERO_LAST_FOUR));
  }

  @Test
  void whenPaymentWithIdDoesNotExistThen404IsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get(PAYMENT_PATH + "/" + UUID.randomUUID()))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.message").value("Payment not found"));
  }

  @Test
  void whenPaymentIdIsNotAUuidThen400IsReturned() throws Exception {
    mvc.perform(MockMvcRequestBuilders.get(PAYMENT_PATH + "/not-a-uuid"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value("Invalid payment id"));
  }

  private static String paymentJson(String cardNumber) {
    return """
        {"card_number":"%s","expiry_month":%d,"expiry_year":%d,
         "currency":"%s","amount":%d,"cvv":"%s"}
        """.formatted(cardNumber, FUTURE_EXPIRY.getMonthValue(), FUTURE_EXPIRY.getYear(),
            CURRENCY, AMOUNT, CVV);
  }

  private ResultActions postPayment(String body) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.post(PAYMENT_PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body));
  }

  private ResultActions postPayment(String body, String idempotencyKey) throws Exception {
    return mvc.perform(MockMvcRequestBuilders.post(PAYMENT_PATH)
        .contentType(MediaType.APPLICATION_JSON)
        .header(IDEMPOTENCY_KEY_HEADER, idempotencyKey)
        .content(body));
  }

  // The Spring context, and so the stored keys, is shared by every test in this class
  private static String uniqueKey() {
    return UUID.randomUUID().toString();
  }

  @Test
  void whenBankAuthorisesThenAuthorizedPaymentIsReturned() throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").isNotEmpty())
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value(AUTHORIZED_LAST_FOUR))
        .andExpect(jsonPath("$.expiry_month").value(FUTURE_EXPIRY.getMonthValue()))
        .andExpect(jsonPath("$.expiry_year").value(FUTURE_EXPIRY.getYear()))
        .andExpect(jsonPath("$.currency").value(CURRENCY))
        .andExpect(jsonPath("$.amount").value(AMOUNT));
  }

  @Test
  void whenBankDeclinesThenDeclinedPaymentIsReturned() throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(false, ""));

    postPayment(paymentJson(DECLINED_CARD_NUMBER))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("Declined"));
  }

  @Test
  void whenCardNumberIsInvalidThenRejectedWithoutCallingBank() throws Exception {
    postPayment(paymentJson("123"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors").value(
            hasItem("card_number must be 14-19 numeric characters")));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenBodyIsEmptyObjectThenRejectedWithEveryErrorSorted() throws Exception {
    postPayment("{}")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors", contains(
            "amount is required",
            "card_number is required",
            "currency is required",
            "cvv is required",
            "expiry_month is required",
            "expiry_year is required")));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenExpiryIsInThePastThenRejected() throws Exception {
    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER).replace(
        "\"expiry_year\":" + FUTURE_EXPIRY.getYear(), "\"expiry_year\":2020"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors", contains("expiry date must be in the future")));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenJsonIsMalformedThenRejected() throws Exception {
    postPayment("{\"card_number\":")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors[0]").value("request body is missing or malformed"));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenAmountIsDecimalThenRejected() throws Exception {
    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER).replace("\"amount\":" + AMOUNT, "\"amount\":10.5"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors[0]").value("request body is missing or malformed"));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenBodyIsMissingThenRejected() throws Exception {
    mvc.perform(MockMvcRequestBuilders.post(PAYMENT_PATH).contentType(MediaType.APPLICATION_JSON))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"));
  }

  @Test
  void whenBankIsUnavailableThen503IsReturned() throws Exception {
    when(bankClientOperations.process(any())).thenThrow(new BankUnavailableException("down"));

    postPayment(paymentJson(BANK_UNAVAILABLE_CARD_NUMBER))
        .andExpect(status().isServiceUnavailable())
        .andExpect(jsonPath("$.message").value("Acquiring bank is unavailable"));
  }

  @Test
  void whenPaymentIsProcessedThenItCanBeRetrievedById() throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    String body = postPayment(paymentJson(AUTHORIZED_CARD_NUMBER))
        .andExpect(status().isOk())
        .andReturn().getResponse().getContentAsString();
    String id = JsonPath.read(body, "$.id");

    mvc.perform(MockMvcRequestBuilders.get(PAYMENT_PATH + "/" + id))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id))
        .andExpect(jsonPath("$.status").value("Authorized"))
        .andExpect(jsonPath("$.card_number_last_four").value(AUTHORIZED_LAST_FOUR))
        .andExpect(jsonPath("$.expiry_month").value(FUTURE_EXPIRY.getMonthValue()))
        .andExpect(jsonPath("$.expiry_year").value(FUTURE_EXPIRY.getYear()))
        .andExpect(jsonPath("$.currency").value(CURRENCY))
        .andExpect(jsonPath("$.amount").value(AMOUNT));
  }

  @Test
  void responsesNeverContainTheFullCardNumber() throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    String processed = postPayment(paymentJson(AUTHORIZED_CARD_NUMBER))
        .andReturn().getResponse().getContentAsString();
    String retrieved = mvc.perform(
            MockMvcRequestBuilders.get(PAYMENT_PATH + "/" + JsonPath.read(processed, "$.id")))
        .andReturn().getResponse().getContentAsString();
    String rejected = postPayment(paymentJson(AUTHORIZED_CARD_NUMBER).replace("\"" + CURRENCY + "\"", "\"JPY\""))
        .andReturn().getResponse().getContentAsString();

    assertThat(processed).doesNotContain(AUTHORIZED_CARD_NUMBER);
    assertThat(retrieved).doesNotContain(AUTHORIZED_CARD_NUMBER);
    assertThat(rejected).doesNotContain(AUTHORIZED_CARD_NUMBER);
  }

  @Test
  void whenRetriedWithTheSameKeyThenTheSamePaymentIsReplayedWithoutCallingTheBankAgain()
      throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));
    String key = uniqueKey();

    String first = postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), key)
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist(IDEMPOTENT_REPLAYED_HEADER))
        .andReturn().getResponse().getContentAsString();
    String retry = postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), key)
        .andExpect(status().isOk())
        .andExpect(header().string(IDEMPOTENT_REPLAYED_HEADER, "true"))
        .andReturn().getResponse().getContentAsString();

    assertThat(retry).isEqualTo(first);
    verify(bankClientOperations, times(1)).process(any());
  }

  @Test
  void whenPostedWithoutAKeyThenEachRequestCreatesANewPayment() throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    String first = postPayment(paymentJson(AUTHORIZED_CARD_NUMBER))
        .andExpect(header().doesNotExist(IDEMPOTENT_REPLAYED_HEADER))
        .andReturn().getResponse().getContentAsString();
    String second = postPayment(paymentJson(AUTHORIZED_CARD_NUMBER))
        .andExpect(header().doesNotExist(IDEMPOTENT_REPLAYED_HEADER))
        .andReturn().getResponse().getContentAsString();

    assertThat((String) JsonPath.read(second, "$.id")).isNotEqualTo(JsonPath.read(first, "$.id"));
    verify(bankClientOperations, times(2)).process(any());
  }

  @Test
  void whenTheKeyIsStillInProgressThen409IsReturned() throws Exception {
    String key = uniqueKey();
    idempotencyRepository.reserve(key);

    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), key)
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.message")
            .value("A request with this idempotency key is already in progress"));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenTheBankWasUnavailableThenARetryWithTheSameKeyReachesTheBank() throws Exception {
    when(bankClientOperations.process(any()))
        .thenThrow(new BankUnavailableException("down"))
        .thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));
    String key = uniqueKey();

    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), key)
        .andExpect(status().isServiceUnavailable());
    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), key)
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist(IDEMPOTENT_REPLAYED_HEADER))
        .andExpect(jsonPath("$.status").value("Authorized"));
  }

  @Test
  void whenTheKeyIsTheMaximumLengthThenItIsAccepted() throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));

    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), "k".repeat(255))
        .andExpect(status().isOk());
  }

  @Test
  void whenTheKeyIsTooLongThenRejectedWithoutCallingTheBank() throws Exception {
    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), "k".repeat(256))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors", contains(
            "Idempotency-Key must be 1-255 characters and not blank")));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenTheKeyIsBlankThenRejectedWithoutCallingTheBank() throws Exception {
    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), "   ")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"))
        .andExpect(jsonPath("$.errors", contains(
            "Idempotency-Key must be 1-255 characters and not blank")));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenTheKeyIsEmptyThenRejectedWithoutCallingTheBank() throws Exception {
    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), "")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.status").value("Rejected"));

    verifyNoInteractions(bankClientOperations);
  }

  @Test
  void whenTheBodyIsInvalidThenTheKeyIsNotUsedUp() throws Exception {
    when(bankClientOperations.process(any())).thenReturn(new BankPaymentResponse(true, AUTHORIZATION_CODE));
    String key = uniqueKey();

    postPayment(paymentJson("123"), key)
        .andExpect(status().isBadRequest());
    postPayment(paymentJson(AUTHORIZED_CARD_NUMBER), key)
        .andExpect(status().isOk())
        .andExpect(header().doesNotExist(IDEMPOTENT_REPLAYED_HEADER));
  }
}
