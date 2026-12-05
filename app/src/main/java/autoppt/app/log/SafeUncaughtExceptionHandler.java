package autoppt.app.log;

import autoppt.core.log.SafeThrowableFormatter;
import java.util.Objects;
import org.slf4j.Logger;

/**
 * The default uncaught-exception handler (security-design S3). It covers platform threads, virtual
 * threads and the Swing thread, and writes the exception's safe text to the log instead of printing
 * it to the console. Nothing is ever printed.
 */
public final class SafeUncaughtExceptionHandler implements Thread.UncaughtExceptionHandler {

  private static final SafeThrowableFormatter FORMATTER = new SafeThrowableFormatter();

  private final Logger log;

  public SafeUncaughtExceptionHandler(Logger log) {
    this.log = Objects.requireNonNull(log, "log");
  }

  @Override
  public void uncaughtException(Thread thread, Throwable throwable) {
    try {
      log.error("uncaught thread={}\n{}", thread.getName(), FORMATTER.format(throwable));
    } catch (RuntimeException ignored) {
      // Logging failed: say nothing rather than print to the console.
    }
  }
}
