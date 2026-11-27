package com.checkout.payment.gateway.cucumber.steps;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.cucumber.support.HttpClient;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import org.springframework.beans.factory.annotation.Autowired;

public class ActuatorSteps {

  @Autowired
  private HttpClient http;

  @When("the operator requests {string} on the management port")
  public void theOperatorRequestsOnTheManagementPort(String path) {
    http.getFromActuator(path);
  }

  @When("someone requests {string} on the API port")
  public void someoneRequestsOnTheApiPort(String path) {
    http.getFromApi(path);
  }

  @Then("the response contains {string}")
  public void theResponseContains(String text) {
    assertThat(http.lastResponse().getBody()).contains(text);
  }
}
