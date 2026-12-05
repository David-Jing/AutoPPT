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
class RetryPolicyTest {

  private final List<Duration> waits = new ArrayList<>();
  private final Sleeper sleeper = waits::add;

  private RetryPolicy policy(double jitterFraction) {
    return new RetryPolicy(sleeper, () -> jitterFraction);
  }

  /** A call that fails with the given failures in order, then answers "ok". */
  private static RetryPolicy.PortCall<String> failing(PortFailure... failures) {
    Deque<PortFailure> queue = new ArrayDeque<>(List.of(failures));
    return () -> {
      if (!queue.isEmpty()) {
        throw queue.removeFirst();
      }
      return "ok";
    };
  }

  @Test
  void successOnFirstTryDoesNotWait() throws PortFailure {
    assertThat(policy(0).run(failing())).isEqualTo("ok");
    assertThat(waits).isEmpty();
  }

  @Test
  void serverBusyIsRetriedAfterOneSecond() throws PortFailure {
    assertThat(policy(0).run(failing(PortFailure.of(Kind.ServerBusy)))).isEqualTo("ok");
    assertThat(waits).containsExactly(Duration.ofSeconds(1));
  }

  @Test
  void timedOutIsRetried() throws PortFailure {
    assertThat(policy(0).run(failing(PortFailure.of(Kind.TimedOut)))).isEqualTo("ok");
    assertThat(waits).hasSize(1);
  }

  @Test
  void threeRetriesWithIncreasingWaitsThenTheLastFailure() {
    RetryPolicy.PortCall<String> call =
        failing(
            PortFailure.of(Kind.ServerBusy),
            PortFailure.of(Kind.ServerBusy),
            PortFailure.of(Kind.ServerBusy),
            new PortFailure(Kind.TimedOut, "LAST"));

    assertThatThrownBy(() -> policy(0).run(call))
        .isInstanceOfSatisfying(PortFailure.class, f -> assertThat(f.code()).isEqualTo("LAST"));
    assertThat(waits)
        .containsExactly(Duration.ofSeconds(1), Duration.ofSeconds(2), Duration.ofSeconds(4));
  }

  @Test
  void jitterAddsUpToTwentyPercent() throws PortFailure {
    policy(0.5).run(failing(PortFailure.of(Kind.ServerBusy), PortFailure.of(Kind.ServerBusy)));

    assertThat(waits).containsExactly(Duration.ofMillis(1100), Duration.ofMillis(2200));
  }

  @Test
  void longerRateLimitHintIsUsed() throws PortFailure {
    policy(0).run(failing(PortFailure.rateLimited(Duration.ofSeconds(3), "SLIDES_429")));

    assertThat(waits).containsExactly(Duration.ofSeconds(3));
  }

  @Test
  void hintOverSixtySecondsStopsTheRetries() {
    PortFailure tooLong = PortFailure.rateLimited(Duration.ofSeconds(61), "SLIDES_429");

    assertThatThrownBy(() -> policy(0).run(failing(tooLong))).isSameAs(tooLong);
    assertThat(waits).isEmpty();
  }

  @Test
  void rateLimitedWithNoHintWaitsTenTwentyAndFortySeconds() {
    RetryPolicy.PortCall<String> call =
        failing(
            PortFailure.of(Kind.RateLimited),
            PortFailure.of(Kind.RateLimited),
            PortFailure.of(Kind.RateLimited),
            PortFailure.of(Kind.RateLimited));

    assertThatThrownBy(() -> policy(0).run(call)).isInstanceOf(PortFailure.class);
    assertThat(waits)
        .containsExactly(Duration.ofSeconds(10), Duration.ofSeconds(20), Duration.ofSeconds(40));
  }

  @Test
  void rateLimitedWithNoHintAddsTheRandomPart() throws PortFailure {
    policy(0.5).run(failing(PortFailure.of(Kind.RateLimited), PortFailure.of(Kind.ServerBusy)));

    assertThat(waits).containsExactly(Duration.ofSeconds(11), Duration.ofMillis(2200));
  }

  @Test
  void aShortHintIsUsedAsGiven() throws PortFailure {
    policy(0.5).run(failing(PortFailure.rateLimited(Duration.ofMillis(300), "SLIDES_429")));

    assertThat(waits).containsExactly(Duration.ofMillis(300));
  }

  @Test
  void otherKindsAreNotRetried() {
    PortFailure notFound = PortFailure.of(Kind.Malformed);

    assertThatThrownBy(() -> policy(0).run(failing(notFound))).isSameAs(notFound);
    assertThat(waits).isEmpty();
  }
}
