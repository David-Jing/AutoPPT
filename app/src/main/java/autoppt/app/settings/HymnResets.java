package autoppt.app.settings;

import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.model.Hymn;
import java.util.List;
import java.util.Optional;

/**
 * What "Reset all local hymn edits" in Settings asks of the main window, whose view model holds the
 * service. Swing thread only.
 */
public interface HymnResets {

  /** A check for updates, or a save or delete for everyone, runs, so no reset may start. */
  boolean resetBlocked();

  /** Runs the watcher each time {@link #resetBlocked} may have changed; replaces any earlier. */
  void watchResetBlocked(Runnable watcher);

  /** No watcher is run from now on. */
  void stopWatchingResetBlocked();

  /**
   * Every file of the shared library arrived and replaced this computer's copy: every hymn edit is
   * cleared, undo with it, and the window takes what was read, as after a check for updates that
   * works.
   *
   * @param configuration the configuration read again; empty when it could not be read, and the one
   *     in use stays
   * @param hymns the hymns of the new copy
   */
  void hymnsReset(Optional<ConfigurationSnapshot> configuration, List<Hymn> hymns);
}
