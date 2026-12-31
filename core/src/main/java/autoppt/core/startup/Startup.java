package autoppt.core.startup;

import autoppt.core.config.Configuration;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.ReleaseCheckerPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs start-up as one linear flow (functional-spec SM1, W1 steps 2 to 7; changed 2026-12-06,
 * simplification: no step timings or budgets): the connection check, the update check (which stops
 * at the new-version screen when a newer release is published; Changed 2026-12-31, u7-packaging
 * code-generation, Step 5), the wizard if setup data is missing, otherwise the library refresh (or
 * the full download when the cache is not complete or the refresh asks for it), then reading the
 * configuration. Each step shows its status. A failed refresh, or a failed full download over a
 * complete cache, opens with the old cache and a note; a failed download with no cache shows the
 * library-not-available screen, whose Try again runs {@link #retryDownload}. The single-copy lock
 * and loading the saved keys come before, in Main.
 */
public final class Startup {

  private static final Logger LOG = LoggerFactory.getLogger(Startup.class);

  private final ConnectivityProbe probe;
  private final ReleaseCheckerPort releases;
  private final LibrarySyncPort library;
  private final SavedDataReader saved;
  private final Configuration configuration;
  private final Version currentVersion;

  /** A start-up over these ports, for the running app's version. */
  public Startup(
      ConnectivityProbe probe,
      ReleaseCheckerPort releases,
      LibrarySyncPort library,
      SavedDataReader saved,
      Configuration configuration,
      Version currentVersion) {
    this.probe = probe;
    this.releases = releases;
    this.library = library;
    this.saved = saved;
    this.configuration = configuration;
    this.currentVersion = currentVersion;
  }

  /** Runs start-up from the connection check and returns the screen to open next. */
  public synchronized StartupResult run(StartupListener listener) {
    listener.status(StartupStatus.CHECKING_CONNECTION);
    boolean connected = probe.isConnected();
    LOG.info("startup connection connected={}", connected);
    if (!connected) {
      return new StartupResult.NoConnection();
    }
    listener.status(StartupStatus.CHECKING_UPDATES);
    Optional<ReleaseInfo> newer = checkForUpdate();
    if (newer.isPresent()) {
      return new StartupResult.NewVersion(newer.get());
    }
    return afterUpdateCheck(listener);
  }

  /**
   * The new-version screen's Continue: runs the rest of start-up from after the update check (the
   * saved data, then the wizard or the library refresh and the main window), as {@link
   * #retryDownload} does for Try again. Nothing else of start-up runs while that screen shows.
   * Added 2026-12-31, u7-packaging code-generation, Step 5.
   */
  public synchronized StartupResult continueAfterNewVersion(StartupListener listener) {
    return afterUpdateCheck(listener);
  }

  private StartupResult afterUpdateCheck(StartupListener listener) {
    SavedData data = saved.read();
    int missing = data.firstMissingStep();
    if (missing > 0) {
      return new StartupResult.Wizard(missing);
    }
    if (!data.cacheComplete()) {
      return downloadThenReady(listener);
    }
    List<StartupNote> notes = new ArrayList<>();
    try {
      RefreshResult result = library.refresh();
      if (!result.tooNew().isEmpty()) {
        notes.add(StartupNote.NEWER_VERSION_NEEDED);
      }
      if (result.fullDownloadNeeded()) {
        downloadOverCompleteCache(listener, notes);
      }
    } catch (PortFailure failure) {
      LOG.warn("startup refresh failed code={} kind={}", failure.code(), failure.kind());
      switch (failure.kind()) {
        case NeedsAppUpdate -> {
          return new StartupResult.UpdateRequired();
        }
        case KeyRejected -> notes.add(StartupNote.NEW_SETUP_FILE_NEEDED);
        default -> notes.add(StartupNote.COULD_NOT_CHECK_UPDATES);
      }
    }
    return ready(listener, notes);
  }

  /** LNA's Try again: runs the full download again, then gets ready. */
  public synchronized StartupResult retryDownload(StartupListener listener) {
    return downloadThenReady(listener);
  }

  /** A newer published release with this computer's zip, or empty (FR16.3, FR16.4). */
  private Optional<ReleaseInfo> checkForUpdate() {
    try {
      return releases.newerThan(currentVersion);
    } catch (PortFailure | RuntimeException ignored) {
      // A failed update check is silent (FR16.5).
      return Optional.empty();
    }
  }

  /**
   * S1d entered from {@code fullDownloadNeeded}: the complete old cache is still there, so a failed
   * full download of any kind, {@code NeedsAppUpdate} included, opens with that cache and the note
   * "Couldn't check for hymn updates", never LNA or UR (functional-spec SM1 S1d, W1 step 6, the
   * error table; verification N-1).
   */
  private void downloadOverCompleteCache(StartupListener listener, List<StartupNote> notes) {
    listener.status(StartupStatus.DOWNLOADING);
    try {
      library.firstDownload(listener::progress);
    } catch (PortFailure failure) {
      LOG.warn(
          "startup download over cache failed code={} kind={}", failure.code(), failure.kind());
      notes.add(StartupNote.COULD_NOT_CHECK_UPDATES);
    }
  }

  private StartupResult downloadThenReady(StartupListener listener) {
    listener.status(StartupStatus.DOWNLOADING);
    try {
      library.firstDownload(listener::progress);
    } catch (PortFailure failure) {
      LOG.warn("startup download failed code={} kind={}", failure.code(), failure.kind());
      return failure.kind() == Kind.NeedsAppUpdate
          ? new StartupResult.UpdateRequired()
          : new StartupResult.LibraryNotAvailable(failure.kind());
    }
    return ready(listener, List.of());
  }

  private StartupResult ready(StartupListener listener, List<StartupNote> notes) {
    listener.status(StartupStatus.GETTING_READY);
    try {
      return new StartupResult.Ready(configuration.load(), notes);
    } catch (PortFailure failure) {
      LOG.warn("startup configuration failed code={} kind={}", failure.code(), failure.kind());
      return new StartupResult.UpdateRequired();
    }
  }
}
