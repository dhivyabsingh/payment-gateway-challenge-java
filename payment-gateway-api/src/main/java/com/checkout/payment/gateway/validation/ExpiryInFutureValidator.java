package com.checkout.payment.gateway.validation;

import com.checkout.payment.gateway.model.PaymentRequest;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.time.Clock;
import java.time.YearMonth;

// Spring creates this through its ConstraintValidatorFactory, which injects the Clock bean.
public class ExpiryInFutureValidator implements ConstraintValidator<ExpiryInFuture, PaymentRequest> {

  private final Clock clock;

  public ExpiryInFutureValidator(Clock clock) {
    this.clock = clock;
  }

  @Override
  public boolean isValid(PaymentRequest request, ConstraintValidatorContext context) {
    Integer month = request.getExpiryMonth();
    Integer year = request.getExpiryYear();
    if (month == null || month < 1 || month > 12 || year == null) {
      return true;
    }
    return isInFuture(month, year);
  }

  // Plain int comparison: YearMonth.of() would throw for a very large year.
  private boolean isInFuture(int month, int year) {
    YearMonth now = YearMonth.now(clock);
    return year > now.getYear() || (year == now.getYear() && month > now.getMonthValue());
  }
}
