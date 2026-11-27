package com.checkout.payment.gateway.cucumber.support;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * URLs of the gateway started by the test, on the random ports Spring Boot picked. The ports are
 * read on each call because they are only known once the web servers have started.
 */
@Component
public class GatewayUrls {

  private final Environment environment;

  public GatewayUrls(Environment environment) {
    this.environment = environment;
  }

  public String api() {
    return "http://localhost:" + environment.getRequiredProperty("local.server.port");
  }

  public String management() {
    return "http://localhost:" + environment.getRequiredProperty("local.management.port");
  }
}
