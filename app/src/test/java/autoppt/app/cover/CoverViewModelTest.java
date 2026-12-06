package autoppt.app.cover;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.cover.CoverViewModel.Shown;
import autoppt.app.log.LogCapture;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.app.work.TaskKind;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.testing.U2;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

@U2
class CoverViewModelTest {

  private static final String MESSAGE =
      "\u26a0 You're not connected to the internet. Connect, then choose Try again.";

  private final FakeConnectivityProbe probe = new FakeConnectivityProbe();
  private final CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
  private final List<CoverViewModel.State> states = new ArrayList<>();
  private final List<String> events = new ArrayList<>();
  private int sleeps;
  private final ConnectionMonitor monitor =
      new ConnectionMonitor(
          probe,
          work,
          duration -> {
            if (++sleeps >= 3) {
              stopMonitor();
            }
          },
          () -> 0L);
  private final CoverViewModel model = new CoverViewModel(monitor, new UiText());

  {
    model.setListener(
        new CoverViewModel.Listener() {
          @Override
          public void changed(CoverViewModel.State state) {
            states.add(state);
          }

          @Override
          public void quit() {
            events.add("quit");
          }
        });
  }

  private void stopMonitor() {
    monitor.stop();
  }

  private CoverViewModel.State last() {
    return states.getLast();
  }

  @Test
  void itStartsHiddenAndSaysNothing() {
    assertThat(model.state().shown()).isEqualTo(Shown.HIDDEN);
    assertThat(model.state().tryAgainEnabled()).isFalse();
    assertThat(states).isEmpty();
  }

  @Test
  void aLostConnectionFromTheMonitorCoversTheWindowWithTryAgainOn() {
    probe.thenAnswer(false, false, false);

    monitor.start();

    assertThat(states).hasSize(1);
    assertThat(last().shown()).isEqualTo(Shown.COVERED);
    assertThat(last().message()).isEqualTo(MESSAGE);
    assertThat(last().tryAgainEnabled()).isTrue();
  }

  @Test
  void theCoverClosesByItselfWhenTheConnectionReturns() {
    probe.thenAnswer(false, true, true);

    monitor.start();

    assertThat(states)
        .extracting(CoverViewModel.State::shown)
        .containsExactly(Shown.COVERED, Shown.HIDDEN);
  }

  @Test
  void tryAgainChecksAtOnceAndHidesTheCoverWhenConnected() {
    monitor.reportLost();

    model.tryAgain();

    assertThat(work.started()).containsExactly(TaskKind.PROBE);
    assertThat(probe.calls()).isEqualTo(1);
    assertThat(last().shown()).isEqualTo(Shown.HIDDEN);
  }

  @Test
  void tryAgainWhileStillOfflineKeepsTheCoverAndTryAgainOnWithTheFocus() {
    // R8-04: Try again is never turned off, so Swing never moves the focus from it to Quit.
    probe.connected(false);
    monitor.reportLost();

    model.tryAgain();

    assertThat(probe.calls()).isEqualTo(1);
    assertThat(states).isNotEmpty().allMatch(CoverViewModel.State::tryAgainEnabled);
    assertThat(last().shown()).isEqualTo(Shown.COVERED);
  }

  @Test
  void aSecondTryAgainDuringACheckStartsNoSecondProbeAndTryAgainStaysOn() {
    model.tryAgain();
    assertThat(work.started()).isEmpty();

    work.hold(TaskKind.PROBE);
    monitor.reportLost();
    model.tryAgain();
    model.tryAgain();
    assertThat(work.started()).containsExactly(TaskKind.PROBE);
    assertThat(work.refused()).isEmpty();
    assertThat(states).isNotEmpty().allMatch(CoverViewModel.State::tryAgainEnabled);

    work.runHeld(TaskKind.PROBE);
    assertThat(probe.calls()).isEqualTo(1);
    assertThat(last().shown()).isEqualTo(Shown.HIDDEN);
  }

  @Test
  void afterAnOfflineCheckTryAgainChecksAgain() {
    probe.connected(false);
    monitor.reportLost();
    model.tryAgain();

    model.tryAgain();

    assertThat(work.started()).containsExactly(TaskKind.PROBE, TaskKind.PROBE);
    assertThat(probe.calls()).isEqualTo(2);
  }

  @Test
  void aFailedCallCoversAtOnceAndRepeatedReportsDoNotStackCovers() {
    probe.connected(false);

    monitor.reportLost();
    monitor.reportLost();
    monitor.reportLost();

    assertThat(states).hasSize(1);
    assertThat(last().shown()).isEqualTo(Shown.COVERED);
    assertThat(probe.calls()).isZero();
  }

  @Test
  void eachTryAgainOnTheCoverLogsItsResultAtInfoOnce() {
    probe.connected(false);
    monitor.reportLost();
    try (LogCapture log = LogCapture.of(ConnectionMonitor.class)) {

      model.tryAgain();
      model.tryAgain();

      assertThat(log.infoAndAbove())
          .containsExactly(
              "INFO connection check connected=false", "INFO connection check connected=false");
    }
  }

  @Test
  void quitAsksTheAppToQuit() {
    monitor.reportLost();

    model.quit();

    assertThat(events).containsExactly("quit");
  }
}
