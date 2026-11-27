package com.checkout.payment.gateway.repository;

import static com.checkout.payment.gateway.TestConstants.FIXED_CLOCK;
import static com.checkout.payment.gateway.TestConstants.IDEMPOTENCY_KEY;
import static org.assertj.core.api.Assertions.assertThat;

import com.checkout.payment.gateway.repository.IdempotencyRepository.Reservation;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class IdempotencyRepositoryTest {

  private final IdempotencyRepository repository = new IdempotencyRepository(FIXED_CLOCK);

  @Test
  void newKeyIsReserved() {
    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.reserved());
  }

  @Test
  void reservedKeyIsInProgressUntilCompleted() {
    repository.reserve(IDEMPOTENCY_KEY);

    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.inProgress());
  }

  @Test
  void completedKeyReturnsItsPaymentId() {
    UUID paymentId = UUID.randomUUID();
    repository.reserve(IDEMPOTENCY_KEY);

    repository.complete(IDEMPOTENCY_KEY, paymentId);

    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.completed(paymentId));
  }

  @Test
  void releasedKeyCanBeReservedAgain() {
    repository.reserve(IDEMPOTENCY_KEY);

    repository.release(IDEMPOTENCY_KEY);

    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.reserved());
  }

  @Test
  void completingAnUnreservedKeyStoresNothing() {
    repository.complete(IDEMPOTENCY_KEY, UUID.randomUUID());

    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.reserved());
  }

  @Test
  void keysAreIndependent() {
    UUID paymentId = UUID.randomUUID();
    repository.reserve(IDEMPOTENCY_KEY);
    repository.complete(IDEMPOTENCY_KEY, paymentId);

    assertThat(repository.reserve("another-key")).isEqualTo(Reservation.reserved());
    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.completed(paymentId));
  }

  @Test
  void completedKeyIsStillKeptJustBeforeItExpires() {
    MutableClock clock = new MutableClock();
    IdempotencyRepository repository = new IdempotencyRepository(clock);
    UUID paymentId = UUID.randomUUID();
    repository.reserve(IDEMPOTENCY_KEY);
    repository.complete(IDEMPOTENCY_KEY, paymentId);

    clock.advance(IdempotencyRepository.TIME_TO_LIVE.minusSeconds(1));

    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.completed(paymentId));
  }

  @Test
  void expiredKeyCanBeReservedAgain() {
    MutableClock clock = new MutableClock();
    IdempotencyRepository repository = new IdempotencyRepository(clock);
    repository.reserve(IDEMPOTENCY_KEY);
    repository.complete(IDEMPOTENCY_KEY, UUID.randomUUID());

    clock.advance(IdempotencyRepository.TIME_TO_LIVE);

    assertThat(repository.reserve(IDEMPOTENCY_KEY)).isEqualTo(Reservation.reserved());
  }

  @Test
  void onlyOneConcurrentRequestReservesAKey() throws Exception {
    int threads = 16;
    ExecutorService executor = Executors.newFixedThreadPool(threads);
    CountDownLatch start = new CountDownLatch(1);
    Callable<Reservation> reserve = () -> {
      start.await();
      return repository.reserve(IDEMPOTENCY_KEY);
    };
    try {
      List<Future<Reservation>> futures = IntStream.range(0, threads)
          .mapToObj(i -> executor.submit(reserve))
          .toList();
      start.countDown();

      List<Reservation> results = futures.stream().map(IdempotencyRepositoryTest::get).toList();

      assertThat(results).filteredOn(Reservation.reserved()::equals).hasSize(1);
      assertThat(results).filteredOn(Reservation.inProgress()::equals).hasSize(threads - 1);
    } finally {
      executor.shutdownNow();
    }
  }

  private static Reservation get(Future<Reservation> future) {
    try {
      return future.get();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  /** A clock that starts at FIXED_CLOCK's instant and only moves when told to. */
  private static final class MutableClock extends Clock {

    private Instant now = FIXED_CLOCK.instant();

    void advance(Duration duration) {
      now = now.plus(duration);
    }

    @Override
    public Instant instant() {
      return now;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }
  }
}
