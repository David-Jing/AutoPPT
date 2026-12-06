package autoppt.app.connection;

import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.ports.PortFailure;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.Sleeper;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Watches the connection after start-up (functional-spec SM3, W5; performance-design D1). One
 * long-lived {@link TaskKind#CONNECTION_MONITOR} task asks the probe, waits 5 seconds through the
 * injected {@link Sleeper}, and asks again until {@link #stop()}. Every answer is moved to the UI
 * thread, where a change raises one "lost" or "restored" event. A call that failed with {@code
 * ConnectionLost} reports it with {@link #reportLost()}, so the cover shows at once; a lost event
 * does not stop a call in flight.
 *
 * <p>Logging: only a change is logged, a loss at WARN and a recovery at INFO with the outage's
 * length from the injected {@link MonotonicClock}; the loop's unchanged answers are left to the
 * probe's own DEBUG line. Each {@link #checkNow()} logs its result at INFO.
 *
 * <p>The state is changed only on the UI thread.
 */
@Singleton
public final class ConnectionMonitor {

  /** Receives the changes, on the UI thread. */
  public interface Listener {
    void lost();

    void restored();

    /** A {@link #checkNow()} answered, changed or not. */
    default void checked(boolean connected) {}
  }

  /** The time between two checks (FR1.3, FR1.6). */
  public static final Duration INTERVAL = Duration.ofSeconds(5);

  private static final Logger LOG = LoggerFactory.getLogger(ConnectionMonitor.class);

  private final ConnectivityProbe probe;
  private final BackgroundWork work;
  private final Sleeper sleeper;
  private final List<Listener> listeners = new CopyOnWriteArrayList<>();
  private final MonotonicClock clock;
  private volatile boolean running;

  /** Starts true: the monitor starts after a start-up whose check said connected. */
  private boolean connected = true;

  /** The clock's reading when the connection was lost; UI thread. */
  private long lostAt;

  @Inject
  public ConnectionMonitor(
      ConnectivityProbe probe, BackgroundWork work, Sleeper sleeper, MonotonicClock clock) {
    this.probe = probe;
    this.work = work;
    this.sleeper = sleeper;
    this.clock = clock;
  }

  public void addListener(Listener listener) {
    listeners.add(listener);
  }

  public void removeListener(Listener listener) {
    listeners.remove(listener);
  }

  /** True unless the last answer, or a failed call, said the connection is lost. UI thread. */
  public boolean isConnected() {
    return connected;
  }

  /** Starts the loop; does nothing when it already runs. */
  public void start() {
    if (running) {
      return;
    }
    running = true;
    boolean started =
        work.run(
            TaskKind.CONNECTION_MONITOR,
            context -> {
              loop(context);
              return null;
            },
            TaskListener.ignoring());
    if (!started) {
      running = false;
    }
  }

  /** Ends the loop after its current wait. */
  public void stop() {
    running = false;
  }

  private void loop(BackgroundWork.TaskContext context) throws InterruptedException {
    while (running) {
      boolean answer = probe.isConnected();
      context.toUi(() -> update(answer));
      if (!running) {
        return;
      }
      sleeper.sleep(INTERVAL);
    }
  }

  /** One check at once, for the cover's Try again (W5 step 2). */
  public void checkNow() {
    work.run(
        TaskKind.PROBE,
        context -> probe.isConnected(),
        new TaskListener<Boolean>() {
          @Override
          public void succeeded(Boolean answer) {
            answered(answer);
          }

          @Override
          public void failed(PortFailure failure) {
            // The probe never throws (contract C1); a failed task means no answer.
            answered(false);
          }
        });
  }

  private void answered(boolean answer) {
    // Asked for by the person, so its result is logged every time; the loop's checks are not.
    LOG.info("connection check connected={}", answer);
    update(answer);
    for (Listener listener : listeners) {
      listener.checked(answer);
    }
  }

  /** A call ended with {@code ConnectionLost}: show the cover now. UI thread. */
  public void reportLost() {
    update(false);
  }

  private void update(boolean answer) {
    if (answer == connected) {
      return;
    }
    connected = answer;
    if (answer) {
      LOG.info("connection restored after-ms={}", (clock.nanoTime() - lostAt) / 1_000_000);
    } else {
      lostAt = clock.nanoTime();
      LOG.warn("connection lost");
    }
    for (Listener listener : listeners) {
      if (answer) {
        listener.restored();
      } else {
        listener.lost();
      }
    }
  }
}
