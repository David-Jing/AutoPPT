package autoppt.core.startup;

/** Receives the start-up status lines and the download progress, from the start-up thread. */
@FunctionalInterface
public interface StartupListener {
  /** The start-up has moved to this status line. */
  void status(StartupStatus status);

  /** The full download's progress, 0 to 1. */
  default void progress(double fraction) {}
}
