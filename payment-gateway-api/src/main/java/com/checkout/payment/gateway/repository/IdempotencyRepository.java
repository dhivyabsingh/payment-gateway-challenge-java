package com.checkout.payment.gateway.repository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Repository;

/**
 * Remembers which idempotency keys have been used and the payment each one produced.
 *
 * <p>A key is reserved before the bank is called, so concurrent requests with the same key can't
 * both reach the bank. Keys expire {@link #TIME_TO_LIVE} after they were first reserved. Expired
 * keys are only replaced when they are used again, not removed in the background.
 */
@Repository
public class IdempotencyRepository {

  static final Duration TIME_TO_LIVE = Duration.ofHours(24);

  private final Map<String, Entry> entries = new ConcurrentHashMap<>();
  private final Clock clock;

  public IdempotencyRepository(Clock clock) {
    this.clock = clock;
  }

  /**
   * Reserves the key if it is new or expired. Otherwise reports what is already stored for it.
   * Atomic: when several threads reserve the same key, exactly one gets {@code RESERVED}.
   */
  public Reservation reserve(String key) {
    Instant now = clock.instant();
    Entry reservation = new Entry(null, now);
    Entry current = entries.compute(key,
        (k, existing) -> existing == null || existing.isExpired(now) ? reservation : existing);

    if (current == reservation) {
      return Reservation.reserved();
    }
    return current.paymentId() == null
        ? Reservation.inProgress()
        : Reservation.completed(current.paymentId());
  }

  /** Records the payment for a reserved key, so later requests with the key replay it. */
  public void complete(String key, UUID paymentId) {
    entries.computeIfPresent(key, (k, existing) -> new Entry(paymentId, existing.createdAt()));
  }

  /** Frees a reserved key after a failure, so the client can retry with it. */
  public void release(String key) {
    entries.remove(key);
  }

  public enum State { RESERVED, IN_PROGRESS, COMPLETED }

  /** The outcome of {@link #reserve}. {@code paymentId} is only set when {@code COMPLETED}. */
  public record Reservation(State state, UUID paymentId) {

    public static Reservation reserved() {
      return new Reservation(State.RESERVED, null);
    }

    public static Reservation inProgress() {
      return new Reservation(State.IN_PROGRESS, null);
    }

    public static Reservation completed(UUID paymentId) {
      return new Reservation(State.COMPLETED, paymentId);
    }
  }

  // paymentId is null while the request is still in progress
  private record Entry(UUID paymentId, Instant createdAt) {

    boolean isExpired(Instant now) {
      return !now.isBefore(createdAt.plus(TIME_TO_LIVE));
    }
  }
}
