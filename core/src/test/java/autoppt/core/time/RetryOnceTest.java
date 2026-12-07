package autoppt.core.time;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;

@U2
class RetryOnceTest {

  private final List<Duration> waits = new ArrayList<>();
  private final RetryOnce retry = new RetryOnce(waits::add);
  private int calls;

  /** A call that fails with the given failures in order, then answers "ok". */
  private RetryOnce.PortCall<String> failing(PortFailure... failures) {
    Deque<PortFailure> queue = new ArrayDeque<>(List.of(failures));
    return () -> {
      calls++;
      if (!queue.isEmpty()) {
        throw queue.removeFirst();
      }
      return "ok";
    };
  }

  @Test
  void successOnTheFirstTryDoesNotWait() throws PortFailure {
    assertThat(retry.run(failing())).isEqualTo("ok");
    assertThat(calls).isEqualTo(1);
    assertThat(waits).isEmpty();
  }

  @Test
  void aServerErrorIsRetriedOnceAfterTwoSecondsWhenThereIsNoHint() throws PortFailure {
    assertThat(retry.run(failing(PortFailure.of(Kind.ServerBusy)))).isEqualTo("ok");
    assertThat(calls).isEqualTo(2);
    assertThat(waits).containsExactly(Duration.ofSeconds(2));
  }

  @Test
  void aRateLimitWaitsForItsHintAndAHintOverFiveSecondsIsCapped() throws PortFailure {
    assertThat(retry.run(failing(PortFailure.rateLimited(Duration.ofSeconds(3), "X"))))
        .isEqualTo("ok");
    assertThat(retry.run(failing(PortFailure.rateLimited(Duration.ofSeconds(60), "X"))))
        .isEqualTo("ok");
    assertThat(waits).containsExactly(Duration.ofSeconds(3), Duration.ofSeconds(5));
  }

  @Test
  void aSecondFailureIsThrownAndNothingIsTriedAThirdTime() {
    assertThatThrownBy(
            () ->
                retry.run(
                    failing(PortFailure.of(Kind.ServerBusy), PortFailure.of(Kind.ServerBusy))))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.ServerBusy));
    assertThat(calls).isEqualTo(2);
    assertThat(waits).hasSize(1);
  }

  @Test
  void otherFailuresAreNotRetried() {
    for (Kind kind :
        List.of(Kind.TimedOut, Kind.ConnectionLost, Kind.SignInExpired, Kind.AccessDenied)) {
      calls = 0;
      assertThatThrownBy(() -> retry.run(failing(PortFailure.of(kind))))
          .isInstanceOfSatisfying(PortFailure.class, f -> assertThat(f.kind()).isEqualTo(kind));
      assertThat(calls).as(kind.name()).isEqualTo(1);
    }
    assertThat(waits).isEmpty();
  }

  @Test
  void anInterruptedWaitIsUnexpectedAndKeepsTheInterrupt() {
    RetryOnce interrupted =
        new RetryOnce(
            wait -> {
              throw new InterruptedException();
            });

    assertThatThrownBy(() -> interrupted.run(failing(PortFailure.of(Kind.ServerBusy))))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Unexpected));
    assertThat(Thread.interrupted()).isTrue();
  }
}
