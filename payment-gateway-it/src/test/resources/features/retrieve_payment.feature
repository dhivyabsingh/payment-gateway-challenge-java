Feature: Retrieve a payment
  As a merchant
  I want to retrieve a payment I processed earlier by its id
  So that I can check its details and outcome

  Scenario: Retrieve an authorized payment
    Given the merchant has submitted a payment for card "2222405343248877"
    When the merchant retrieves the payment
    Then the response status is 200
    And the payment response is:
      | status                | Authorized |
      | card_number_last_four | 8877       |
      | expiry_month          | 4          |
      | expiry_year           | 2030       |
      | currency              | GBP        |
      | amount                | 100        |
    And the retrieved payment matches the processed payment

  Scenario: Retrieve a declined payment
    Given the merchant has submitted a payment for card "2222405343248878"
    When the merchant retrieves the payment
    Then the response status is 200
    And the payment response is:
      | status                | Declined |
      | card_number_last_four | 8878     |
      | expiry_month          | 4        |
      | expiry_year           | 2030     |
      | currency              | GBP      |
      | amount                | 100      |
    And the retrieved payment matches the processed payment

  Scenario: The payment does not exist
    When the merchant retrieves payment "00000000-0000-0000-0000-000000000000"
    Then the response status is 404
    And the error message is "Payment not found"

  Scenario: The payment id is not a UUID
    When the merchant retrieves payment "not-a-uuid"
    Then the response status is 400
    And the error message is "Invalid payment id"
