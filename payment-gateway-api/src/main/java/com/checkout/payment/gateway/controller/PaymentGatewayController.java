package com.checkout.payment.gateway.controller;

import com.checkout.payment.gateway.exception.InvalidIdempotencyKeyException;
import com.checkout.payment.gateway.model.ErrorResponse;
import com.checkout.payment.gateway.model.PaymentRequest;
import com.checkout.payment.gateway.model.PaymentResponse;
import com.checkout.payment.gateway.model.ProcessedPayment;
import com.checkout.payment.gateway.model.RejectedPaymentResponse;
import com.checkout.payment.gateway.service.PaymentGatewayService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lets a merchant process a card payment through the acquiring bank and look it up later.
 *
 * <p>The error responses are built by {@code CommonExceptionHandler}. They are listed here with
 * {@code @ApiResponse} because springdoc can't work out their status codes from handlers that
 * return a {@code ResponseEntity}.
 */
@RestController
@RequestMapping("/api")
@Tag(name = "Payments", description = "Process card payments and retrieve them by id")
public class PaymentGatewayController {

  private static final String JSON = "application/json";
  static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
  static final String IDEMPOTENT_REPLAYED_HEADER = "Idempotent-Replayed";
  private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 255;

  private final PaymentGatewayService paymentGatewayService;

  public PaymentGatewayController(PaymentGatewayService paymentGatewayService) {
    this.paymentGatewayService = paymentGatewayService;
  }

  /**
   * Returns a payment this gateway has processed. Only the last four card digits are returned.
   *
   * @param id the id returned when the payment was processed
   * @return the payment, with status {@code Authorized} or {@code Declined}
   */
  @GetMapping("/v1/payment/{id}")
  @Operation(
      summary = "Retrieve a payment",
      description = "Returns a previously processed payment. Rejected payments are not stored, "
          + "so they can't be retrieved.")
  @ApiResponse(responseCode = "200", description = "Payment found",
      content = @Content(mediaType = JSON,
          schema = @Schema(implementation = PaymentResponse.class)))
  @ApiResponse(responseCode = "400", description = "The id is not a UUID",
      content = @Content(mediaType = JSON,
          schema = @Schema(implementation = ErrorResponse.class),
          examples = @ExampleObject(value = "{\"message\":\"Invalid payment id\"}")))
  @ApiResponse(responseCode = "404", description = "No payment exists with this id",
      content = @Content(mediaType = JSON,
          schema = @Schema(implementation = ErrorResponse.class),
          examples = @ExampleObject(value = "{\"message\":\"Payment not found\"}")))

  public ResponseEntity<PaymentResponse> getPaymentById(
      @Parameter(description = "Payment id returned by POST /api/v1/payment")
      @PathVariable UUID id) {

    return new ResponseEntity<>(paymentGatewayService.getPaymentById(id), HttpStatus.OK);
  }

  /**
   * Validates the payment, sends it to the acquiring bank and stores the result.
   *
   * <p>An invalid request is rejected without calling the bank, and is not stored. If the bank
   * fails or can't be reached, nothing is stored.
   *
   * <p>With an {@code Idempotency-Key}, the payment is processed once per key. A retry with the
   * same key returns the stored payment with {@code Idempotent-Replayed: true}, whatever its body
   * says. A key is freed if the request is rejected or the bank is unavailable.
   *
   * @param idempotencyKey optional, 1-255 characters, chosen by the client
   * @param request the card details, amount (in minor units) and currency
   * @return the stored payment, with status {@code Authorized} or {@code Declined}
   */
  @PostMapping("/v1/payment")
  @Operation(
      summary = "Process a payment",
      description = "Validates the request and sends it to the acquiring bank. A declined "
          + "payment is still a 200: the request was valid and the bank answered. Send an "
          + "Idempotency-Key to retry safely: a retry with the same key returns the original "
          + "payment without calling the bank again, even if the body is different.")
  @ApiResponse(responseCode = "200", description = "The bank authorized or declined the payment,"
      + " or this is a retry with a used Idempotency-Key and the original payment is returned",
      headers = @Header(name = IDEMPOTENT_REPLAYED_HEADER,
          description = "\"true\" when the payment was returned for a used Idempotency-Key. "
              + "Absent otherwise."),
      content = @Content(mediaType = JSON,
          schema = @Schema(implementation = PaymentResponse.class)))
  @ApiResponse(responseCode = "400",
      description = "Rejected: the request failed validation, the body is missing or malformed,"
          + " or the Idempotency-Key is blank or too long. The bank was not called.",
      content = @Content(mediaType = JSON,
          schema = @Schema(implementation = RejectedPaymentResponse.class),
          examples = @ExampleObject(value = "{\"status\":\"Rejected\",\"errors\":"
              + "[\"card_number must be 14-19 numeric characters\","
              + "\"expiry date must be in the future\"]}")))
  @ApiResponse(responseCode = "409",
      description = "A request with the same Idempotency-Key is still being processed",
      content = @Content(mediaType = JSON,
          schema = @Schema(implementation = ErrorResponse.class),
          examples = @ExampleObject(value = "{\"message\":\"A request with this idempotency key "
              + "is already in progress\"}")))
  @ApiResponse(responseCode = "503",
      description = "The acquiring bank returned an error, timed out or couldn't be reached",
      content = @Content(mediaType = JSON,
          schema = @Schema(implementation = ErrorResponse.class),
          examples = @ExampleObject(value = "{\"message\":\"Acquiring bank is unavailable\"}")))

  public ResponseEntity<PaymentResponse> processPayment(
      @Parameter(description = "Optional key, 1-255 characters, that makes retries safe. Use a "
          + "new key for each new payment. Keys expire after 24 hours.")
      @RequestHeader(value = IDEMPOTENCY_KEY_HEADER, required = false) String idempotencyKey,
      @Valid @RequestBody PaymentRequest request) {

    if (idempotencyKey == null) {
      return ResponseEntity.ok(paymentGatewayService.processPayment(request));
    }
    checkIdempotencyKey(idempotencyKey);
    ProcessedPayment result = paymentGatewayService.processPayment(request, idempotencyKey);
    if (result.replayed()) {
      return ResponseEntity.ok().header(IDEMPOTENT_REPLAYED_HEADER, "true").body(result.payment());
    }
    return ResponseEntity.ok(result.payment());
  }

  private static void checkIdempotencyKey(String idempotencyKey) {
    if (idempotencyKey.isBlank() || idempotencyKey.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
      throw new InvalidIdempotencyKeyException(
          IDEMPOTENCY_KEY_HEADER + " must be 1-" + MAX_IDEMPOTENCY_KEY_LENGTH
              + " characters and not blank");
    }
  }
}
