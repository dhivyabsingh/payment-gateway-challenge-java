Feature: Process a payment
  As a merchant
  I want to process a card payment through the payment gateway
  So that I know whether it was authorized, declined or rejected

  Scenario: The bank authorises the payment
    When the merchant submits a payment for card "2222405343248877"
    Then the response status is 200
    And the payment response is:
      | status                | Authorized |
      | card_number_last_four | 8877       |
      | expiry_month          | 4          |
      | expiry_year           | 2030       |
      | currency              | GBP        |
      | amount                | 100        |
    And the "payments" metric with tag "status=Authorized" increased by 1

  Scenario: The bank declines the payment
    When the merchant submits a payment for card "2222405343248878"
    Then the response status is 200
    And the payment response is:
      | status                | Declined |
      | card_number_last_four | 8878     |
      | expiry_month          | 4        |
      | expiry_year           | 2030     |
      | currency              | GBP      |
      | amount                | 100      |
    And the "payments" metric with tag "status=Declined" increased by 1

  Scenario: The gateway rejects an invalid payment
    When the merchant submits a payment for card "123"
    Then the response status is 400
    And the payment status is "Rejected"
    And the errors include "card_number must be 14-19 numeric characters"
    And the "payments" metric with tag "status=Rejected" increased by 1

  Scenario: The bank is unavailable
    When the merchant submits a payment for card "2222405343248870"
    Then the response status is 503
    And the error message is "Acquiring bank is unavailable"
    And the "bank.unavailable" metric increased by 1
