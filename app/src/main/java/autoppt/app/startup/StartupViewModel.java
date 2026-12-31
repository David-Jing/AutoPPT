package autoppt.app.startup;

import autoppt.app.AppInfo;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.model.ReleaseInfo;
import autoppt.core.ports.PortFailure;
import autoppt.core.startup.Startup;
import autoppt.core.startup.StartupListener;
import autoppt.core.startup.StartupNote;
import autoppt.core.startup.StartupResult;
import autoppt.core.startup.StartupStatus;
import autoppt.core.time.Sleeper;
import jakarta.inject.Inject;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * The start-up screen (functional-spec SM1, W1; mockup M0), with no Swing in it. {@link Startup}
 * runs as one {@link TaskKind#STARTUP} task, never on the UI thread; its status lines and the
 * download progress are moved to the UI thread. The no-connection state checks again by itself
 * every 5 seconds through a {@link TaskKind#NO_CONNECTION_RECHECK} wait. Every method runs on the
 * UI thread.
 */
public final class StartupViewModel {

  /** The state of the screen (SM1). */
  public enum Phase {
    CHECKING_CONNECTION,
    NO_CONNECTION,
    CHECKING_UPDATES,
    DOWNLOADING,
    GETTING_READY,
    LIBRARY_NOT_AVAILABLE,
    UPDATE_REQUIRED,
    /** A newer release is published: Download and Continue (M0c; added 2026-12-31, U7 Step 6). */
    NEW_VERSION,
    /** The next screen was opened. */
    DONE
  }

  /**
   * What the screen shows.
   *
   * @param progress the download's fraction, 0 to 1; shown only while downloading
   * @param downloadAndContinueShown the new-version screen's buttons (added 2026-12-31, U7 Step 6)
   * @param nextStep the line under the message after Download; empty until then
   */
  public record State(
      Phase phase,
      String version,
      String message,
      double progress,
      boolean tryAgainShown,
      boolean quitShown,
      boolean escapeQuits,
      boolean downloadAndContinueShown,
      String nextStep) {
    public State {
      Objects.requireNonNull(phase, "phase");
      Objects.requireNonNull(version, "version");
      Objects.requireNonNull(message, "message");
      Objects.requireNonNull(nextStep, "nextStep");
    }
  }

  /** The view and the screen flow, told on the UI thread. */
  public interface Listener {
    void changed(State state);

    /** Open the wizard at its first missing step (R7). */
    void openWizard(int firstStep);

    /**
     * Open the main window with the configuration and start-up's notes for its bottom bar (W1;
     * Changed 2026-12-25, u4-service-builder code-generation, Step 18: was the slice window).
     */
    void openMainWindow(ConfigurationSnapshot configuration, List<String> notes);

    /** Download was chosen: open the new version's link in the browser (added 2026-12-31). */
    void openLink(URI link);

    /** Quit was chosen, or Escape on a screen where it quits. */
    void quit();
  }

  /** The no-connection screen checks again by itself after this (FR1.3). */
  public static final Duration RECHECK = Duration.ofSeconds(5);

  private final Startup startup;
  private final BackgroundWork work;
  private final Sleeper sleeper;
  private final UiText text;
  private Listener listener;
  private Phase phase = Phase.CHECKING_CONNECTION;
  private String message;
  private double progress;

  /** True when the LNA shown came from {@link StartupResult.LibraryNotAvailable}. */
  private boolean downloadFailed;

  /** The newer release the new-version screen shows; null on any other screen. */
  private ReleaseInfo newRelease;

  /** True once Download was pressed on the new-version screen. */
  private boolean downloadPressed;

  @Inject
  public StartupViewModel(Startup startup, BackgroundWork work, Sleeper sleeper, UiText text) {
    this.startup = startup;
    this.work = work;
    this.sleeper = sleeper;
    this.text = text;
    this.message = text.get("startup.checkingConnection");
  }

  public State state() {
    boolean tryAgain = phase == Phase.NO_CONNECTION || phase == Phase.LIBRARY_NOT_AVAILABLE;
    boolean quit = tryAgain || phase == Phase.UPDATE_REQUIRED;
    boolean escapeQuits = phase == Phase.LIBRARY_NOT_AVAILABLE || phase == Phase.UPDATE_REQUIRED;
    boolean newVersion = phase == Phase.NEW_VERSION;
    return new State(
        phase,
        text.get("startup.version", AppInfo.VERSION),
        message,
        progress,
        tryAgain,
        quit,
        escapeQuits,
        newVersion,
        newVersion && downloadPressed ? text.get("startup.downloading") : "");
  }

  /** Runs start-up from the connection check (W1 step 2). */
  public void start(Listener listener) {
    this.listener = Objects.requireNonNull(listener, "listener");
    runStartup(false);
  }

  /**
   * Try again: in NC it checks the connection again; in LNA it runs the full download again, but
   * only when the LNA came from a failed download. After an unexpected failure of the start-up task
   * it runs the whole start-up again, from the connection check (review R8-02).
   */
  public void tryAgain() {
    if (phase == Phase.NO_CONNECTION) {
      runStartup(false);
    } else if (phase == Phase.LIBRARY_NOT_AVAILABLE) {
      runStartup(downloadFailed);
    }
  }

  /** Quit, or closing the window: always quits during start-up. */
  public void quit() {
    listener.quit();
  }

  /**
   * Escape: quits on LNA and UR, means Continue on the new-version screen, and does nothing
   * elsewhere (M0, M0c; Changed 2026-12-31, u7-packaging code-generation, Step 6).
   */
  public void escape() {
    if (phase == Phase.NEW_VERSION) {
      continueStartup();
    } else if (state().escapeQuits()) {
      listener.quit();
    }
  }

  /**
   * Download on the new-version screen: opens the release's link in the browser, shows the
   * next-step line and keeps the screen; it can be pressed again (Q2 A). Added 2026-12-31,
   * u7-packaging code-generation, Step 6.
   */
  public void download() {
    if (phase != Phase.NEW_VERSION) {
      return;
    }
    newRelease.downloadUrls().values().stream().findFirst().ifPresent(listener::openLink);
    downloadPressed = true;
    listener.changed(state());
  }

  /** Continue on the new-version screen: start-up carries on from after the update check. */
  public void continueStartup() {
    if (phase == Phase.NEW_VERSION) {
      runStartup(Run.AFTER_NEW_VERSION);
    }
  }

  /** Which part of start-up a task runs. */
  private enum Run {
    FROM_START,
    RETRY_DOWNLOAD,
    AFTER_NEW_VERSION
  }

  private void runStartup(boolean retryDownload) {
    runStartup(retryDownload ? Run.RETRY_DOWNLOAD : Run.FROM_START);
  }

  private void runStartup(Run run) {
    if (work.isRunning(TaskKind.STARTUP)) {
      return;
    }
    // Shown before the task starts: its own status lines and its end come after this.
    switch (run) {
      case RETRY_DOWNLOAD -> {
        progress = 0;
        show(Phase.DOWNLOADING, text.get("startup.checkingUpdates"));
      }
      case AFTER_NEW_VERSION -> show(Phase.CHECKING_UPDATES, text.get("startup.checkingUpdates"));
      case FROM_START -> show(Phase.CHECKING_CONNECTION, text.get("startup.checkingConnection"));
    }
    work.run(
        TaskKind.STARTUP,
        context -> {
          StartupListener toUi =
              new StartupListener() {
                @Override
                public void status(StartupStatus status) {
                  context.toUi(() -> showStatus(status));
                }

                @Override
                public void progress(double fraction) {
                  context.toUi(() -> showProgress(fraction));
                }
              };
          return switch (run) {
            case FROM_START -> startup.run(toUi);
            case RETRY_DOWNLOAD -> startup.retryDownload(toUi);
            case AFTER_NEW_VERSION -> startup.continueAfterNewVersion(toUi);
          };
        },
        new TaskListener<StartupResult>() {
          @Override
          public void succeeded(StartupResult result) {
            finish(result);
          }

          @Override
          public void failed(PortFailure failure) {
            // Startup handles every port failure; anything else is shown with the LNA screen's
            // generic message, and Try again then runs the whole start-up again.
            downloadFailed = false;
            show(Phase.LIBRARY_NOT_AVAILABLE, text.get("library.couldNotGet"));
          }
        });
  }

  private void showStatus(StartupStatus status) {
    switch (status) {
      case CHECKING_CONNECTION ->
          show(Phase.CHECKING_CONNECTION, text.get("startup.checkingConnection"));
      case CHECKING_UPDATES -> show(Phase.CHECKING_UPDATES, text.get("startup.checkingUpdates"));
      case DOWNLOADING -> {
        progress = 0;
        show(Phase.DOWNLOADING, text.get("startup.checkingUpdates"));
      }
      case GETTING_READY -> show(Phase.GETTING_READY, text.get("startup.gettingReady"));
    }
  }

  private void showProgress(double fraction) {
    progress = Math.max(0, Math.min(1, fraction));
    listener.changed(state());
  }

  private void finish(StartupResult result) {
    switch (result) {
      case StartupResult.NoConnection ignored -> {
        show(Phase.NO_CONNECTION, text.get("connection.lost"));
        scheduleRecheck();
      }
      case StartupResult.Wizard wizard -> {
        show(Phase.DONE, message);
        listener.openWizard(wizard.firstStep());
      }
      case StartupResult.UpdateRequired ignored ->
          show(Phase.UPDATE_REQUIRED, text.get("startup.updateRequired"));
      case StartupResult.LibraryNotAvailable lna -> {
        downloadFailed = true;
        show(Phase.LIBRARY_NOT_AVAILABLE, libraryMessage(lna.kind()));
      }
      case StartupResult.NewVersion newVersion -> {
        newRelease = newVersion.release();
        downloadPressed = false;
        show(Phase.NEW_VERSION, text.get("startup.newVersion", newRelease.version()));
      }
      case StartupResult.Ready ready -> {
        show(Phase.DONE, message);
        listener.openMainWindow(ready.configuration(), notes(ready.notes()));
      }
    }
  }

  /** NC checks again by itself after 5 seconds (R5), unless Try again got there first. */
  private void scheduleRecheck() {
    work.run(
        TaskKind.NO_CONNECTION_RECHECK,
        context -> {
          sleeper.sleep(RECHECK);
          return null;
        },
        new TaskListener<Object>() {
          @Override
          public void succeeded(Object ignored) {
            if (phase == Phase.NO_CONNECTION) {
              runStartup(false);
            }
          }

          @Override
          public void failed(PortFailure failure) {
            // Interrupted when the app quits; nothing to do.
          }
        });
  }

  /** The LNA message for the failure kind (the functional spec's error table). */
  private String libraryMessage(PortFailure.Kind kind) {
    return switch (kind) {
      case ConnectionLost -> text.get("library.connectionLost");
      case TimedOut -> text.get("library.tooLong");
      case KeyRejected -> text.get("library.keyRejected");
      default -> text.get("library.couldNotGet");
    };
  }

  private List<String> notes(List<StartupNote> notes) {
    return notes.stream()
        .map(
            note ->
                switch (note) {
                  case COULD_NOT_CHECK_UPDATES -> text.get("note.couldNotCheckUpdates");
                  case NEW_SETUP_FILE_NEEDED -> text.get("note.newSetupFile");
                  case NEWER_VERSION_NEEDED -> text.get("note.newerVersion");
                })
        .toList();
  }

  private void show(Phase next, String line) {
    phase = next;
    message = line;
    listener.changed(state());
  }
}
