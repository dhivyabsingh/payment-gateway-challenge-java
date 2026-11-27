Feature: Actuator health and metrics
  As an operator
  I want health and metrics on a separate management port
  So that I can monitor the gateway without exposing these endpoints to merchants

  Scenario: The gateway reports that it is healthy
    When the operator requests "/health" on the management port
    Then the response status is 200
    And the response contains "\"status\":\"UP\""

  Scenario: Actuator is not available on the API port
    When someone requests "/actuator/health" on the API port
    Then the response status is 404
