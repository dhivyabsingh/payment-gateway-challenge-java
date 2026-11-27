package com.checkout.payment.gateway.cucumber.steps;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.cucumber.support.HttpClient;
import io.cucumber.java.en.Then;
import org.springframework.beans.factory.annotation.Autowired;

public class CommonSteps {

  @Autowired
  private HttpClient http;

  @Then("the response status is {int}")
  public void theResponseStatusIs(int expectedStatus) {
    assertThat(http.lastResponse().getStatusCode().value()).isEqualTo(expectedStatus);
  }

  @Then("the response header {string} is {string}")
  public void theResponseHeaderIs(String name, String value) {
    assertThat(http.lastResponse().getHeaders().get(name)).containsExactly(value);
  }

  @Then("the response has no {string} header")
  public void theResponseHasNoHeader(String name) {
    assertThat(http.lastResponse().getHeaders().containsKey(name)).isFalse();
  }
}
