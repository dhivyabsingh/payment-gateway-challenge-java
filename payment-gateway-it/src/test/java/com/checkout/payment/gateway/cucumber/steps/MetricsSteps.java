package com.checkout.payment.gateway.cucumber.steps;

import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.cucumber.support.ActuatorMetrics;
import io.cucumber.java.Before;
import io.cucumber.java.en.Then;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;

public class MetricsSteps {

  @Autowired
  private ActuatorMetrics metrics;

  @Before
  public void recordMetricsBeforeScenario() {
    metrics.recordValuesBeforeScenario();
  }

  @Then("the {string} metric increased by {int}")
  public void theMetricIncreasedBy(String metric, int increase) {
    assertThat(metrics.increaseSinceScenarioStarted(metric, Map.of())).isEqualTo(increase);
  }

  // tag is written as name=value, e.g. "status=Authorized"
  @Then("the {string} metric with tag {string} increased by {int}")
  public void theMetricWithTagIncreasedBy(String metric, String tag, int increase) {
    String[] nameAndValue = tag.split("=", 2);
    assertThat(metrics.increaseSinceScenarioStarted(metric, Map.of(nameAndValue[0], nameAndValue[1])))
        .isEqualTo(increase);
  }
}
