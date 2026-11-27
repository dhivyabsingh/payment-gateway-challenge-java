package com.checkout.payment.gateway.cucumber.support;

import io.cucumber.spring.ScenarioScope;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.stereotype.Component;

/**
 * Reads the gateway's metrics from /actuator/prometheus so steps can check how much a metric
 * changed during a scenario. Metrics are named as in the code (e.g. "bank.unavailable"); a
 * counter appears in Prometheus with dots as underscores and a "_total" suffix.
 */
@Component
@ScenarioScope
public class ActuatorMetrics {

  // e.g.  payments_total{status="Authorized",} 3.0
  private static final Pattern SAMPLE = Pattern.compile("^(\\w+)(?:\\{(.*)})?\\s+(\\S+)$");
  private static final Pattern LABEL = Pattern.compile("(\\w+)=\"([^\"]*)\"");

  private final TestRestTemplate restTemplate = new TestRestTemplate();
  private final GatewayUrls urls;
  private List<Sample> valuesBeforeScenario = List.of();

  public ActuatorMetrics(GatewayUrls urls) {
    this.urls = urls;
  }

  public void recordValuesBeforeScenario() {
    valuesBeforeScenario = scrape();
  }

  public double increaseSinceScenarioStarted(String metric, Map<String, String> tags) {
    return valueOf(scrape(), metric, tags) - valueOf(valuesBeforeScenario, metric, tags);
  }

  // A metric that hasn't been recorded yet has no samples, so it counts as 0
  private static double valueOf(List<Sample> samples, String metric, Map<String, String> tags) {
    String name = metric.replace('.', '_');
    return samples.stream()
        .filter(sample -> sample.name().equals(name) || sample.name().equals(name + "_total"))
        .filter(sample -> sample.labels().entrySet().containsAll(tags.entrySet()))
        .mapToDouble(Sample::value)
        .sum();
  }

  private List<Sample> scrape() {
    String body = restTemplate.getForObject(
        urls.management() + "/actuator/prometheus", String.class);
    return body.lines()
        .filter(line -> !line.startsWith("#"))
        .map(SAMPLE::matcher)
        .filter(Matcher::matches)
        .map(match -> new Sample(match.group(1), labels(match.group(2)),
            Double.parseDouble(match.group(3))))
        .toList();
  }

  private static Map<String, String> labels(String text) {
    Map<String, String> labels = new HashMap<>();
    if (text != null) {
      Matcher label = LABEL.matcher(text);
      while (label.find()) {
        labels.put(label.group(1), label.group(2));
      }
    }
    return labels;
  }

  private record Sample(String name, Map<String, String> labels, double value) {
  }
}
