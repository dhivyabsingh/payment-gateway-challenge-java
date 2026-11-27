package com.checkout.payment.gateway.cucumber.support;

import io.cucumber.spring.ScenarioScope;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Sends requests to the gateway and keeps the last response for the Then steps. */
@Component
@ScenarioScope
public class HttpClient {

  // TestRestTemplate returns 4xx and 5xx responses instead of throwing
  private final TestRestTemplate restTemplate = new TestRestTemplate();

  private final GatewayUrls urls;

  private ResponseEntity<String> lastResponse;

  public HttpClient(GatewayUrls urls) {
    this.urls = urls;
  }

  public void getFromApi(String path) {
    lastResponse = restTemplate.getForEntity(urls.api() + path, String.class);
  }

  public void postJsonToApi(String path, String body) {
    postJsonToApi(path, body, new HttpHeaders());
  }

  public void postJsonToApi(String path, String body, HttpHeaders headers) {
    headers.setContentType(MediaType.APPLICATION_JSON);
    lastResponse = restTemplate.postForEntity(urls.api() + path,
        new HttpEntity<>(body, headers), String.class);
  }

  public void getFromActuator(String path) {
    lastResponse = restTemplate.getForEntity(
        urls.management() + "/actuator" + path, String.class);
  }

  public ResponseEntity<String> lastResponse() {
    return lastResponse;
  }
}
