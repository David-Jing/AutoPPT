package autoppt.app.settings;

import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.model.Hymn;
import java.util.List;
import java.util.Optional;

/**
 * What Reload all hymns in Settings asks of the main window, whose view model holds the service (U5
 * functional-spec W8, R15, R16; performance-design D5). Swing thread only. Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 17.
 */
public interface HymnReloads {

  /** A check for updates, or a save or delete for everyone, runs, so no reload may start. */
  boolean reloadBlocked();

  /** Runs the watcher each time {@link #reloadBlocked} may have changed; replaces any earlier. */
  void watchReloadBlocked(Runnable watcher);

  /** No watcher is run from now on. */
  void stopWatchingReloadBlocked();

  /**
   * Every file of the shared library arrived and replaced this computer's copy: every hymn edit is
   * cleared, undo with it, and the window takes what was read, as after a check for updates that
   * works (W8 step 5).
   *
   * @param configuration the configuration read again; empty when it could not be read, and the one
   *     in use stays
   * @param hymns the hymns of the new copy
   */
  void hymnsReloaded(Optional<ConfigurationSnapshot> configuration, List<Hymn> hymns);
}
