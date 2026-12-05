package autoppt.core.time;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

@U2
class CallDeadlineTest {

  private static final Duration LIMIT = Duration.ofMillis(200);

  @Test
  void aQuickCallReturnsItsValueOnAVirtualThread() throws Exception {
    String answer =
        CallDeadline.run(LIMIT, "QUICK", () -> "ok " + Thread.currentThread().isVirtual());

    assertThat(answer).isEqualTo("ok true");
  }

  @Test
  void aCallPastTheLimitEndsTimedOutAtTheLimitAndItsThreadIsInterrupted() throws Exception {
    CountDownLatch interrupted = new CountDownLatch(1);
    long start = System.nanoTime();

    assertThatThrownBy(
            () ->
                CallDeadline.run(
                    LIMIT,
                    "SLOW",
                    () -> {
                      try {
                        Thread.sleep(10_000);
                      } catch (InterruptedException e) {
                        interrupted.countDown();
                      }
                      return "late";
                    }))
        .isInstanceOfSatisfying(
            PortFailure.class,
            f -> {
              assertThat(f.kind()).isEqualTo(Kind.TimedOut);
              assertThat(f.code()).isEqualTo("SLOW_TIMED_OUT");
            });

    long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
    assertThat(elapsedMillis).isBetween(LIMIT.toMillis() - 10, LIMIT.toMillis() * 4);
    assertThat(interrupted.await(2, TimeUnit.SECONDS)).isTrue();
  }

  @Test
  void aTimedOutCallReturnsOnlyAfterTheCancelledCallHasStopped() {
    AtomicBoolean finished = new AtomicBoolean();

    assertThatThrownBy(
            () ->
                CallDeadline.run(
                    LIMIT,
                    "QUIET",
                    () -> {
                      try {
                        Thread.sleep(10_000);
                      } catch (InterruptedException e) {
                        // Work that does not stop at once on interrupt, like a file write.
                        busyFor(Duration.ofMillis(150));
                        finished.set(true);
                      }
                      return "late";
                    }))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.TimedOut));

    assertThat(finished).as("the call stopped before run returned").isTrue();
  }

  @Test
  void aCallThatIgnoresItsInterruptIsAwaitedOnlyForTheGrace() throws Exception {
    CountDownLatch release = new CountDownLatch(1);
    Duration grace = Duration.ofMillis(300);
    long start = System.nanoTime();
    try {
      assertThatThrownBy(
              () ->
                  CallDeadline.run(
                      LIMIT,
                      grace,
                      "STUCK",
                      () -> {
                        awaitUninterruptibly(release);
                        return "late";
                      }))
          .isInstanceOfSatisfying(
              PortFailure.class,
              f -> {
                assertThat(f.kind()).isEqualTo(Kind.TimedOut);
                assertThat(f.code()).isEqualTo("STUCK_TIMED_OUT");
              });
    } finally {
      release.countDown();
    }

    long elapsedMillis = (System.nanoTime() - start) / 1_000_000;
    assertThat(elapsedMillis)
        .isBetween(
            LIMIT.toMillis() + grace.toMillis() - 10, (LIMIT.toMillis() + grace.toMillis()) * 3);
  }

  private static void busyFor(Duration time) {
    long end = System.nanoTime() + time.toNanos();
    while (System.nanoTime() < end) {
      Thread.onSpinWait();
    }
  }

  private static void awaitUninterruptibly(CountDownLatch latch) {
    boolean interrupted = false;
    while (true) {
      try {
        latch.await();
        break;
      } catch (InterruptedException e) {
        interrupted = true;
      }
    }
    if (interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  @Test
  void aPortFailureFromTheCallIsThrownUnchanged() {
    PortFailure failure = PortFailure.rateLimited(Duration.ofSeconds(3), "SLIDES_429");

    assertThatThrownBy(
            () ->
                CallDeadline.run(
                    LIMIT,
                    "WRITE",
                    () -> {
                      throw failure;
                    }))
        .isSameAs(failure);
  }

  @Test
  void anyOtherExceptionFromTheCallIsUnexpectedAndKeepsItsCause() {
    assertThatThrownBy(
            () ->
                CallDeadline.run(
                    LIMIT,
                    "READ",
                    () -> {
                      throw new IllegalStateException("library bug");
                    }))
        .isInstanceOfSatisfying(
            PortFailure.class,
            f -> {
              assertThat(f.kind()).isEqualTo(Kind.Unexpected);
              assertThat(f.code()).isEqualTo("READ_UNEXPECTED");
              assertThat(f.getCause()).isInstanceOf(IllegalStateException.class);
              assertThat(f.getMessage()).doesNotContain("library bug");
            });
  }

  @Test
  void anInterruptedCallerCancelsTheCallAndKeepsItsInterruptFlag() throws Exception {
    CountDownLatch callStarted = new CountDownLatch(1);
    CountDownLatch callInterrupted = new CountDownLatch(1);
    AtomicReference<Object> outcome = new AtomicReference<>();
    AtomicReference<Boolean> flagKept = new AtomicReference<>();
    Thread caller =
        Thread.ofVirtual()
            .start(
                () -> {
                  try {
                    CallDeadline.run(
                        Duration.ofSeconds(30),
                        "WAIT",
                        () -> {
                          callStarted.countDown();
                          try {
                            Thread.sleep(30_000);
                          } catch (InterruptedException e) {
                            callInterrupted.countDown();
                          }
                          return null;
                        });
                  } catch (PortFailure f) {
                    outcome.set(f.code());
                    flagKept.set(Thread.currentThread().isInterrupted());
                  }
                });
    assertThat(callStarted.await(2, TimeUnit.SECONDS)).isTrue();

    caller.interrupt();
    caller.join(2_000);

    assertThat(outcome.get()).isEqualTo("WAIT_INTERRUPTED");
    assertThat(flagKept.get()).isTrue();
    assertThat(callInterrupted.await(2, TimeUnit.SECONDS)).isTrue();
  }
}
