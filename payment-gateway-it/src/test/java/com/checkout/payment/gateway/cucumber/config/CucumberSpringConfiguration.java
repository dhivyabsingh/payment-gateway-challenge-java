package com.checkout.payment.gateway.cucumber.config;

import com.checkout.payment.gateway.PaymentGatewayApplication;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Starts the gateway in this JVM with the local profile, on random API and management ports,
 * and points it at the bank simulator running in Docker. The app starts once for all scenarios.
 */
@CucumberContextConfiguration
@SpringBootTest(classes = PaymentGatewayApplication.class,
    webEnvironment = WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
// Spring Boot tests turn off metrics export unless asked; the scenarios read /actuator/prometheus
@AutoConfigureObservability
public class CucumberSpringConfiguration {

  @DynamicPropertySource
  static void bankSimulatorUrl(DynamicPropertyRegistry registry) {
    registry.add("endpoints.bank.base-url", BankSimulatorContainer::baseUrl);
  }
}
