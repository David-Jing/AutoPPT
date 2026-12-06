package autoppt.app.connection;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.log.LogCapture;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.testing.U2;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class ConnectionMonitorTest {

  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final List<String> events = new ArrayList<>();
  private final List<Duration> waits = new ArrayList<>();
  private final LogCapture log = LogCapture.of(ConnectionMonitor.class);
  private ConnectionMonitor monitor;
  private int sleepsBeforeStop;

  /** The test's monotonic clock: each 5 s wait moves it on 5 s, nothing else does. */
  private long nanos;

  @AfterEach
  void restoreLogging() {
    log.close();
  }

  private ConnectionMonitor monitor() {
    monitor =
        new ConnectionMonitor(
            probe,
            work,
            duration -> {
              waits.add(duration);
              nanos += duration.toNanos();
              if (waits.size() >= sleepsBeforeStop) {
                monitor.stop();
              }
            },
            () -> nanos);
    monitor.addListener(
        new ConnectionMonitor.Listener() {
          @Override
          public void lost() {
            events.add("lost");
          }

          @Override
          public void restored() {
            events.add("restored");
          }

          @Override
          public void checked(boolean connected) {
            events.add("checked " + connected);
          }
        });
    return monitor;
  }

  @Test
  void theLoopRaisesOneLostAndOneRestoredEventAsTheAnswersChange() {
    probe.thenAnswer(true, false, false, false, true, true);
    sleepsBeforeStop = 6;

    monitor().start();

    assertThat(events).containsExactly("lost", "restored");
    assertThat(probe.calls()).isEqualTo(6);
    assertThat(monitor.isConnected()).isTrue();
    assertThat(work.started()).containsExactly(TaskKind.CONNECTION_MONITOR);
  }

  @Test
  void theLoopWaitsFiveSecondsBetweenChecksAndStopsWhenAsked() {
    sleepsBeforeStop = 3;

    monitor().start();

    assertThat(waits)
        .containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(5), Duration.ofSeconds(5));
    assertThat(probe.calls()).isEqualTo(3);
    assertThat(events).isEmpty();
    assertThat(work.isRunning(TaskKind.CONNECTION_MONITOR)).isFalse();
  }

  @Test
  void aFailedCallReportsLostAtOnceAndTryAgainChecksAtOnce() {
    monitor();
    probe.connected(false);

    monitor.reportLost();
    monitor.reportLost();
    monitor.checkNow();
    probe.connected(true);
    monitor.checkNow();

    assertThat(events).containsExactly("lost", "checked false", "restored", "checked true");
    assertThat(work.started()).containsExactly(TaskKind.PROBE, TaskKind.PROBE);
  }

  @Test
  void repeatedConnectedChecksByTheLoopLogNothingAtInfo() {
    // The first check after start agrees with start-up (connected), so it is no change either.
    probe.thenAnswer(true, true, true, true);
    sleepsBeforeStop = 4;

    monitor().start();

    assertThat(probe.calls()).isEqualTo(4);
    assertThat(log.infoAndAbove()).isEmpty();
  }

  @Test
  void aLossLogsOneWarnAndTheRecoveryOneInfoWithTheOutageDuration() {
    probe.thenAnswer(true, false, false, false, true, true);
    sleepsBeforeStop = 6;

    monitor().start();

    // Lost at the second check (5 s), back at the fifth (20 s): out for 15 s.
    assertThat(log.infoAndAbove())
        .containsExactly("WARN connection lost", "INFO connection restored after-ms=15000");
  }

  @Test
  void aFailedCallLogsTheLossOnceAndEachTryAgainLogsItsResultAtInfoOnce() {
    monitor();
    probe.connected(false);

    monitor.reportLost();
    monitor.reportLost();
    monitor.checkNow();
    nanos += 3_000_000_000L;
    probe.connected(true);
    monitor.checkNow();

    assertThat(log.infoAndAbove())
        .containsExactly(
            "WARN connection lost",
            "INFO connection check connected=false",
            "INFO connection check connected=true",
            "INFO connection restored after-ms=3000");
  }
}
