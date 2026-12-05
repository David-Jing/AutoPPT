package autoppt.core.time;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** At most 50 Slides writes in any rolling 60 s (contract C2 Pacing, performance-design D3). */
@U2
class WritePacerTest {

  private long now;
  private final List<Duration> waits = new ArrayList<>();

  /** A sleeper that moves the fake clock on by the time it was asked to wait. */
  private final Sleeper sleeper =
      duration -> {
        waits.add(duration);
        now += duration.toNanos();
      };

  private final WritePacer pacer = new WritePacer(() -> now, sleeper);

  private void writes(int count) throws PortFailure {
    for (int i = 0; i < count; i++) {
      pacer.run(() -> "ok");
    }
  }

  private static long seconds(long s) {
    return Duration.ofSeconds(s).toNanos();
  }

  @Test
  void fiftyWritesInOneMinuteGoThroughWithoutWaiting() throws PortFailure {
    writes(50);

    assertThat(waits).isEmpty();
  }

  @Test
  void theFiftyFirstWriteWaitsUntilTheFirstLeavesTheWindow() throws PortFailure {
    writes(1);
    now = seconds(10);
    writes(49);
    now = seconds(25);

    assertThat(pacer.run(() -> "answer")).isEqualTo("answer");

    assertThat(waits).containsExactly(Duration.ofSeconds(35));
    assertThat(now).isEqualTo(seconds(60));
  }

  @Test
  void writesOlderThanSixtySecondsNoLongerCount() throws PortFailure {
    writes(50);
    now = seconds(60);

    writes(50);

    assertThat(waits).isEmpty();
  }

  @Test
  void aFailedWriteStillCountsAndItsFailureIsThrown() throws PortFailure {
    PortFailure busy = PortFailure.of(Kind.ServerBusy);
    for (int i = 0; i < 50; i++) {
      assertThatThrownBy(
              () ->
                  pacer.run(
                      () -> {
                        throw busy;
                      }))
          .isSameAs(busy);
    }

    writes(1);

    assertThat(waits).containsExactly(Duration.ofSeconds(60));
  }

  @Test
  void anInterruptedWaitIsUnexpectedAndKeepsTheInterruptFlag() throws PortFailure {
    WritePacer interrupted =
        new WritePacer(
            () -> now,
            duration -> {
              throw new InterruptedException();
            });
    for (int i = 0; i < 50; i++) {
      interrupted.run(() -> "ok");
    }

    try {
      assertThatThrownBy(() -> interrupted.run(() -> "never"))
          .isInstanceOfSatisfying(
              PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.Unexpected));
      assertThat(Thread.currentThread().isInterrupted()).isTrue();
    } finally {
      Thread.interrupted();
    }
  }
}
