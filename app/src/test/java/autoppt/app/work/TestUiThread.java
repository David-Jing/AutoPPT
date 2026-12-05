package autoppt.app.work;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * A stand-in for the Swing thread in tests that use real background threads: one named thread that
 * runs posted events in order. A test calls the view model on it, as the screens would.
 */
public final class TestUiThread implements UiThread, AutoCloseable {

  public static final String NAME = "test-ui";

  private final ExecutorService executor =
      Executors.newSingleThreadExecutor(runnable -> new Thread(runnable, NAME));

  /** Events posted after {@link #close()}, when the test has ended, are dropped. */
  @Override
  public void post(Runnable event) {
    try {
      executor.execute(event);
    } catch (RejectedExecutionException closed) {
      // The test is over; a task that ends now has nothing left to tell it.
    }
  }

  /** Runs the action on the UI thread and waits for it, up to the limit. */
  public void call(Runnable action, Duration limit) throws Exception {
    Future<?> done = executor.submit(action);
    done.get(limit.toMillis(), TimeUnit.MILLISECONDS);
  }

  /** Waits until every event posted so far has run. */
  public void awaitIdle(Duration limit) throws InterruptedException {
    CountDownLatch latch = new CountDownLatch(1);
    executor.execute(latch::countDown);
    if (!latch.await(limit.toMillis(), TimeUnit.MILLISECONDS)) {
      throw new IllegalStateException("the UI thread did not become idle");
    }
  }

  public static boolean isUiThread() {
    return NAME.equals(Thread.currentThread().getName());
  }

  @Override
  public void close() {
    executor.shutdownNow();
  }
}
