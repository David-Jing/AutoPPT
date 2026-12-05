package autoppt.core.startup;

/** The status line of the start-up screen (functional-spec SM1). */
public enum StartupStatus {
  /** The internet check is running. */
  CHECKING_CONNECTION,
  /** The update check is running. */
  CHECKING_UPDATES,
  /** The full download of the shared library is running. */
  DOWNLOADING,
  /** The configuration is being read before the main window opens. */
  GETTING_READY
}
