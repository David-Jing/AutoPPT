package autoppt.app.settings;

import java.util.function.Consumer;

/**
 * Check for updates as Settings shows it. The main window's view model does the check, which also
 * matches the hymn rows again and saves; Settings shows its line and turns the button off while it
 * runs. A check goes on when Settings closes. Each time Settings opens, the line starts empty, or
 * says the check is running if one is, and a result shows only when the check ends while Settings
 * is open. Swing thread only. Added 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 4. Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
 * Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20 follow-up.
 */
public interface UpdateChecks {

  /**
   * The update check as it is now.
   *
   * @param line what the check says; empty before the first check and when Settings opens with no
   *     check running
   * @param running a check runs, so the button is off (AC7.6.1)
   */
  record Status(String line, boolean running) {}

  Status updateStatus();

  /** Check for updates (W8); nothing happens while a check runs. */
  void checkForUpdates();

  /**
   * Empties the line, or sets it to say a check is running if one is, then tells the watcher the
   * status now and after each change; it replaces any earlier watcher.
   */
  void watchUpdates(Consumer<Status> watcher);

  /** No watcher is told from now on. */
  void stopWatchingUpdates();
}
