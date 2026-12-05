package autoppt.app.connection;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.testing.U2;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

@U2
class ConnectionMonitorTest {

  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final List<String> events = new ArrayList<>();
  private final List<Duration> waits = new ArrayList<>();
  private ConnectionMonitor monitor;
  private int sleepsBeforeStop;

  private ConnectionMonitor monitor() {
    monitor =
        new ConnectionMonitor(
            probe,
            work,
            duration -> {
              waits.add(duration);
              if (waits.size() >= sleepsBeforeStop) {
                monitor.stop();
              }
            });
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
}
