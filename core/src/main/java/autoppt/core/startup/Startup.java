package autoppt.core.startup;

import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.model.RefreshResult;
import autoppt.core.model.Version;
import autoppt.core.ports.ConnectivityProbe;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.ReleaseCheckerPort;
import autoppt.core.time.MonotonicClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Decides and runs start-up (functional-spec SM1, W1 steps 2 to 7): the connection check, the
 * update check, the wizard decision, the refresh or the full download, and reading the
 * configuration. Each step is timed with a monotonic clock and logged; a step over its budget
 * writes one WARN line and does nothing else (performance-design D6). The single-copy lock and
 * loading the saved keys come before, in Main.
 */
public final class Startup {

  private static final Logger LOG = LoggerFactory.getLogger(Startup.class);

  // Budgets for the normal case (NFR2.2), logged at WARN when passed. They are not failure limits:
  // the adapters enforce those from TimeLimits (5 s for each of these three, NFR2.4).
  private static final Duration CONNECTION_BUDGET = Duration.ofSeconds(1);
  private static final Duration UPDATE_BUDGET = Duration.ofSeconds(1);
  private static final Duration REFRESH_BUDGET = Duration.ofSeconds(3);
  private static final Duration DOWNLOAD_BUDGET = Duration.ofSeconds(30);
  private static final Duration READY_BUDGET = Duration.ofSeconds(1);

  private final ConnectivityProbe probe;
  private final ReleaseCheckerPort releases;
  private final LibrarySyncPort library;
  private final SavedDataReader saved;
  private final Configuration configuration;
  private final MonotonicClock clock;
  private final Version currentVersion;
  private final List<StepTiming> timings = new ArrayList<>();

  /** A start-up over these ports, timed with {@code clock}, for the running app's version. */
  public Startup(
      ConnectivityProbe probe,
      ReleaseCheckerPort releases,
      LibrarySyncPort library,
      SavedDataReader saved,
      Configuration configuration,
      MonotonicClock clock,
      Version currentVersion) {
    this.probe = probe;
    this.releases = releases;
    this.library = library;
    this.saved = saved;
    this.configuration = configuration;
    this.clock = clock;
    this.currentVersion = currentVersion;
  }

  /** Runs start-up from the connection check and returns the screen to open next. */
  public synchronized StartupResult run(StartupListener listener) {
    timings.clear();
    long start = clock.nanoTime();
    listener.status(StartupStatus.CHECKING_CONNECTION);
    boolean connected = timed("probe", CONNECTION_BUDGET, probe::isConnected);
    // The probe logs its own request at DEBUG; this check's result is logged here, once.
    LOG.info("startup connection connected={}", connected);
    if (!connected) {
      return new StartupResult.NoConnection();
    }
    listener.status(StartupStatus.CHECKING_UPDATES);
    timed("update", UPDATE_BUDGET, this::checkForUpdate);
    SavedData data = saved.read();
    int missing = data.firstMissingStep();
    if (missing > 0) {
      return new StartupResult.Wizard(missing);
    }
    StartupResult result =
        data.cacheComplete() ? refreshThenReady(listener) : downloadThenReady(listener);
    LOG.info("startup total ms={}", Duration.ofNanos(clock.nanoTime() - start).toMillis());
    return result;
  }

  /** LNA's Try again: runs the full download again, then gets ready. */
  public synchronized StartupResult retryDownload(StartupListener listener) {
    timings.clear();
    return downloadThenReady(listener);
  }

  /** The step timings of the last run. */
  public synchronized List<StepTiming> timings() {
    return List.copyOf(timings);
  }

  private Optional<?> checkForUpdate() {
    try {
      // U2's checker is a fake; the new-version screen is U7's (R4).
      return releases.newerThan(currentVersion);
    } catch (PortFailure | RuntimeException ignored) {
      return Optional.empty();
    }
  }

  private StartupResult refreshThenReady(StartupListener listener) {
    List<StartupNote> notes = new ArrayList<>();
    try {
      RefreshResult result = timedCall("refresh", REFRESH_BUDGET, library::refresh);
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

  /**
   * S1d entered from {@code fullDownloadNeeded}: the complete old cache is still there, so a failed
   * full download of any kind, {@code NeedsAppUpdate} included, opens with that cache and the note
   * "Couldn't check for hymn updates", never LNA or UR (functional-spec SM1 S1d, W1 step 6, the
   * error table; verification N-1).
   */
  private void downloadOverCompleteCache(StartupListener listener, List<StartupNote> notes) {
    listener.status(StartupStatus.DOWNLOADING);
    try {
      timedCall(
          "download",
          DOWNLOAD_BUDGET,
          () -> {
            library.firstDownload(listener::progress);
            return null;
          });
    } catch (PortFailure failure) {
      LOG.warn(
          "startup download over cache failed code={} kind={}", failure.code(), failure.kind());
      notes.add(StartupNote.COULD_NOT_CHECK_UPDATES);
    }
  }

  private StartupResult downloadThenReady(StartupListener listener) {
    listener.status(StartupStatus.DOWNLOADING);
    try {
      timedCall(
          "download",
          DOWNLOAD_BUDGET,
          () -> {
            library.firstDownload(listener::progress);
            return null;
          });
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
      ConfigurationSnapshot snapshot = timedCall("ready", READY_BUDGET, configuration::load);
      return new StartupResult.Ready(snapshot, notes);
    } catch (PortFailure failure) {
      LOG.warn("startup configuration failed code={} kind={}", failure.code(), failure.kind());
      return new StartupResult.UpdateRequired();
    }
  }

  @FunctionalInterface
  private interface Step<T> {
    T run() throws PortFailure;
  }

  private <T> T timed(String name, Duration budget, java.util.function.Supplier<T> step) {
    long begin = clock.nanoTime();
    try {
      return step.get();
    } finally {
      record(name, budget, begin);
    }
  }

  private <T> T timedCall(String name, Duration budget, Step<T> step) throws PortFailure {
    long begin = clock.nanoTime();
    try {
      return step.run();
    } finally {
      record(name, budget, begin);
    }
  }

  private void record(String name, Duration budget, long begin) {
    StepTiming timing = new StepTiming(name, Duration.ofNanos(clock.nanoTime() - begin), budget);
    timings.add(timing);
    LOG.info("startup step={} ms={}", name, timing.took().toMillis());
    if (timing.overBudget()) {
      LOG.warn("startup step={} over budget ms={}", name, budget.toMillis());
    }
  }
}
