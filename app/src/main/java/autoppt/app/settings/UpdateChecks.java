package autoppt.app.settings;

import java.util.function.Consumer;

/**
 * Check for updates as Settings shows it. The main window's view model does the check, which also
 * matches the hymn rows again and saves; Settings shows its line and turns the button off while it
 * runs. A check goes on when Settings closes, and its last line is there when Settings opens again,
 * for as long as the app runs. Swing thread only. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 4.
 */
public interface UpdateChecks {

  /**
   * The update check as it is now.
   *
   * @param line what the check says; empty before the first check
   * @param running a check runs, so the button is off (AC7.6.1)
   */
  record Status(String line, boolean running) {}

  Status updateStatus();

  /** Check for updates (W8); nothing happens while a check runs. */
  void checkForUpdates();

  /** Tells the watcher the status now and after each change; it replaces any earlier watcher. */
  void watchUpdates(Consumer<Status> watcher);

  /** No watcher is told from now on. */
  void stopWatchingUpdates();
}
