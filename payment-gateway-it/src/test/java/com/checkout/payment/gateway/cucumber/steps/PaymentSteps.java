package com.checkout.payment.gateway.cucumber.steps;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.cucumber.support.HttpClient;
import com.jayway.jsonpath.JsonPath;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;

public class PaymentSteps {

  @Autowired
  private HttpClient http;

  private String processedPayment;

  // Fixed details so the response can be checked in full; only the card number varies
  @When("the merchant submits a payment for card {string}")
  public void theMerchantSubmitsAPayment(String cardNumber) {
    http.postJsonToApi("/api/v1/payment", paymentJson(cardNumber));
  }

  // The gateway runs once for all scenarios, so each scenario must use its own keys
  @When("the merchant submits a payment for card {string} with idempotency key {string}")
  public void theMerchantSubmitsAPaymentWithIdempotencyKey(String cardNumber, String key) {
    HttpHeaders headers = new HttpHeaders();
    headers.set("Idempotency-Key", key);
    http.postJsonToApi("/api/v1/payment", paymentJson(cardNumber), headers);
  }

  @Given("the merchant has submitted a payment for card {string} with idempotency key {string}")
  public void theMerchantHasSubmittedAPaymentWithIdempotencyKey(String cardNumber, String key) {
    theMerchantSubmitsAPaymentWithIdempotencyKey(cardNumber, key);
    assertThat(http.lastResponse().getStatusCode().value()).isEqualTo(200);
    processedPayment = http.lastResponse().getBody();
  }

  private static String paymentJson(String cardNumber) {
    return """
        {"card_number":"%s","expiry_month":4,"expiry_year":2030,
         "currency":"GBP","amount":100,"cvv":"123"}
        """.formatted(cardNumber);
  }

  @Given("the merchant has submitted a payment for card {string}")
  public void theMerchantHasSubmittedAPayment(String cardNumber) {
    theMerchantSubmitsAPayment(cardNumber);
    assertThat(http.lastResponse().getStatusCode().value()).isEqualTo(200);
    processedPayment = http.lastResponse().getBody();
  }

  @When("the merchant retrieves the payment")
  public void theMerchantRetrievesThePayment() {
    String id = JsonPath.read(processedPayment, "$.id");
    http.getFromApi("/api/v1/payment/" + id);
  }

  @When("the merchant retrieves payment {string}")
  public void theMerchantRetrievesPayment(String id) {
    http.getFromApi("/api/v1/payment/" + id);
  }

  @Then("the retrieved payment matches the processed payment")
  public void theRetrievedPaymentMatchesTheProcessedPayment() {
    Map<String, Object> processed = JsonPath.parse(processedPayment).read("$");
    assertThat(readJson("$", Map.class)).isEqualTo(processed);
  }

  @Then("the response is the payment submitted earlier")
  public void theResponseIsThePaymentSubmittedEarlier() {
    theRetrievedPaymentMatchesTheProcessedPayment();
  }

  @Then("the response is a different payment from the one submitted earlier")
  public void theResponseIsADifferentPayment() {
    String earlierId = JsonPath.read(processedPayment, "$.id");
    assertThat(readJson("$.id", String.class)).isNotEqualTo(earlierId);
  }

  @Then("the payment status is {string}")
  public void thePaymentStatusIs(String expectedStatus) {
    assertThat(readJson("$.status", String.class)).isEqualTo(expectedStatus);
  }

  // Checks every field: the id must be a UUID, and all other fields must match the table
  // exactly, with nothing missing and nothing extra
  @Then("the payment response is:")
  public void thePaymentResponseIs(Map<String, String> expected) {
    Map<String, Object> actual = new HashMap<>(readJson("$", Map.class));
    Object id = actual.remove("id");

    assertThat(id).isNotNull();
    assertThat(UUID.fromString(id.toString())).isNotNull();
    Map<String, String> actualAsText = new HashMap<>();
    actual.forEach((field, value) -> actualAsText.put(field, String.valueOf(value)));
    assertThat(actualAsText).isEqualTo(expected);
  }

  @Then("the errors include {string}")
  public void theErrorsInclude(String error) {
    assertThat(readJson("$.errors", List.class)).contains(error);
  }

  @Then("the error message is {string}")
  public void theErrorMessageIs(String message) {
    assertThat(readJson("$.message", String.class)).isEqualTo(message);
  }

  private <T> T readJson(String path, Class<T> type) {
    return JsonPath.parse(http.lastResponse().getBody()).read(path, type);
  }
}
