package autoppt.core.log;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Holds the single {@link Redactor} for the Logback converters, which Logback creates by
 * reflection. This is the one static holder in the app (security-design S3); everything else uses
 * constructor injection. Before {@link #set} is called it gives a redactor with only the fixed
 * patterns, so nothing is ever logged unredacted.
 */
public final class RedactorHolder {

  private static final AtomicReference<Redactor> HOLDER = new AtomicReference<>();
  private static final Redactor PATTERNS_ONLY = new Redactor();

  private RedactorHolder() {}

  /** Installs the app's redactor; called once by Main before Logback is configured. */
  public static void set(Redactor redactor) {
    HOLDER.set(redactor);
  }

  /** The installed redactor, or one with only the fixed patterns. */
  public static Redactor get() {
    Redactor redactor = HOLDER.get();
    return redactor == null ? PATTERNS_ONLY : redactor;
  }

  /** Removes the installed redactor. For tests only. */
  public static void clearForTests() {
    HOLDER.set(null);
  }
}
