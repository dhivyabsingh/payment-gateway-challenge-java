Feature: Retry a payment safely with an idempotency key
  As a merchant
  I want to retry a payment with the same idempotency key
  So that a network failure never charges the customer twice

  Scenario: A retry with the same key returns the original payment
    Given the merchant has submitted a payment for card "2222405343248877" with idempotency key "retry-same-body"
    When the merchant submits a payment for card "2222405343248877" with idempotency key "retry-same-body"
    Then the response status is 200
    And the response header "Idempotent-Replayed" is "true"
    And the response is the payment submitted earlier
    And the "payments" metric with tag "status=Authorized" increased by 1
    And the "payments.idempotent.replayed" metric increased by 1

  # The key isn't checked against the body, so reusing it for another payment returns the first one
  Scenario: A retry with the same key and a different body returns the original payment
    Given the merchant has submitted a payment for card "2222405343248877" with idempotency key "retry-different-body"
    When the merchant submits a payment for card "2222405343248878" with idempotency key "retry-different-body"
    Then the response status is 200
    And the response header "Idempotent-Replayed" is "true"
    And the response is the payment submitted earlier
    And the payment status is "Authorized"

  Scenario: Different keys create different payments
    Given the merchant has submitted a payment for card "2222405343248877" with idempotency key "first-order"
    When the merchant submits a payment for card "2222405343248877" with idempotency key "second-order"
    Then the response status is 200
    And the response has no "Idempotent-Replayed" header
    And the response is a different payment from the one submitted earlier
    And the "payments" metric with tag "status=Authorized" increased by 2

  Scenario: A retry after the bank was unavailable calls the bank again
    When the merchant submits a payment for card "2222405343248870" with idempotency key "bank-down"
    Then the response status is 503
    When the merchant submits a payment for card "2222405343248870" with idempotency key "bank-down"
    Then the response status is 503
    And the "bank.unavailable" metric increased by 2
