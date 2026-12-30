package autoppt.app.settings;

import autoppt.app.AppInfo;
import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.errors.ErrorModel;
import autoppt.core.hymns.ReloadAllHymns;
import autoppt.core.model.Hymn;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.setup.SetupCheck;
import autoppt.core.setup.SetupService;
import jakarta.inject.Inject;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The Settings dialog (functional-spec W9, R25; frontend-components SettingsDialog M6), with no
 * Swing in it. Added 2026-12-25, u4-service-builder code-generation, Step 15.
 *
 * <p>Every method runs on the Swing thread; reading and writing settings.json, the setup file
 * checks and the sign-out run through {@link BackgroundWork}. Saving follows performance-design D3:
 * one {@code SETTINGS_SAVE} at a time, and a change while one runs gets one more save right after
 * it, with the latest values.
 *
 * <p>Reload all hymns (U5 functional-spec W8, R15, R16): after the question, {@link ReloadAllHymns}
 * runs as {@code HYMN_RELOAD}; when every file has arrived, the configuration and the hymns are
 * read in the same task and given to the main window through {@link HymnReloads}. Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 17.
 */
public final class SettingsViewModel {

  private static final Logger LOG = LoggerFactory.getLogger(SettingsViewModel.class);

  /**
   * What the dialog shows.
   *
   * @param loaded the saved settings have been read; until then the controls are off
   * @param name the name field as typed
   * @param busy a setup file is being checked or the sign-out runs, so those buttons are off
   * @param reloadEnabled Reload all hymns may be chosen: off while it runs, while a check for
   *     updates runs and while a save or delete for everyone runs (R16)
   * @param reloading the reload runs, so its progress dialog shows and Check for updates is off
   * @param reloadProgress the download's progress, from 0 to 1
   * @param reloadLine the line next to the button; empty each time Settings opens
   */
  public record State(
      boolean loaded,
      boolean deleteLastWeeks,
      String name,
      Theme theme,
      boolean busy,
      String versionLine,
      boolean reloadEnabled,
      boolean reloading,
      double reloadProgress,
      String reloadLine) {}

  /** The dialog and the main window, told on the Swing thread. */
  public interface Listener {
    void changed(State state);

    /** The theme changed: apply it to every open window at once (R25). */
    void applyTheme(Theme theme);

    /** The result of Replace setup file, for its own dialog (M8c). */
    void showReplaceResult(String line);

    /** The dialog closes. */
    void close();

    /** After Sign out of Google: open the sign-in-again step (M8b). */
    void openSignInAgain();

    /** A settings save failed: open the error dialog (R28, NFR11.1). Added 2026-12-25, Step 15. */
    void showError(ErrorModel.Problem problem, String supportText);

    /**
     * Asks "Reset all local hymn edits?" and waits; true for Reset all local hymn edits (U5 W8 step
     * 2).
     */
    boolean confirmReload();

    /** The download failed and nothing was changed: say so (U5 W8 step 6). */
    void showReloadFailed();
  }

  /** What is written to settings.json; the name only when one was chosen at close. */
  private record Values(boolean deleteLastWeeks, Theme theme, Optional<String> name) {}

  /** The saved settings, read off the Swing thread. */
  private record Saved(boolean deleteLastWeeks, Theme theme, String name) {}

  private final BackgroundWork work;
  private final UserSettings settings;
  private final SetupService setup;
  private final GoogleAuthPort auth;
  private final ConnectionMonitor monitor;
  private final ErrorModel errors;
  private final UiText text;
  private final ReloadAllHymns reload;
  private final LibrarySyncPort library;
  private final Configuration configuration;
  private final HymnReloads mainWindow;

  private boolean reloading;
  private double reloadProgress;
  private String reloadLine = "";

  private Listener listener;
  private boolean loaded;
  private boolean deleteLastWeeks = true;
  private Theme theme = Theme.LIGHT;
  private String savedName = "";
  private String name = "";
  private Optional<String> nameToSave = Optional.empty();
  private boolean busy;
  private boolean changedSinceSaveStarted;

  @Inject
  public SettingsViewModel(
      BackgroundWork work,
      UserSettings settings,
      SetupService setup,
      GoogleAuthPort auth,
      ConnectionMonitor monitor,
      ErrorModel errors,
      UiText text,
      ReloadAllHymns reload,
      LibrarySyncPort library,
      Configuration configuration,
      HymnReloads mainWindow) {
    this.work = work;
    this.settings = settings;
    this.setup = setup;
    this.auth = auth;
    this.monitor = monitor;
    this.errors = errors;
    this.text = text;
    this.reload = reload;
    this.library = library;
    this.configuration = configuration;
    this.mainWindow = mainWindow;
  }

  /** Settings opens: the saved values are read off the Swing thread. */
  public void open(Listener viewListener) {
    listener = Objects.requireNonNull(viewListener, "listener");
    loaded = false;
    reloadLine = "";
    mainWindow.watchReloadBlocked(this::changed);
    changed();
    work.run(
        TaskKind.LOAD,
        context ->
            new Saved(settings.deleteLastWeeks(), settings.theme(), settings.name().orElse("")),
        new TaskListener<Saved>() {
          @Override
          public void succeeded(Saved saved) {
            deleteLastWeeks = saved.deleteLastWeeks();
            theme = saved.theme();
            savedName = saved.name();
            name = saved.name();
            loaded = true;
            changed();
          }

          @Override
          public void failed(PortFailure failure) {
            // UserSettings reads a missing or broken file as the defaults, so this is unexpected.
            LOG.warn("settings not read {}", failure.code());
            loaded = true;
            changed();
          }
        });
  }

  public State state() {
    return new State(
        loaded,
        deleteLastWeeks,
        name,
        theme,
        busy,
        text.get("settings.version", AppInfo.VERSION),
        loaded && !reloading && !mainWindow.reloadBlocked(),
        reloading,
        reloadProgress,
        reloadLine);
  }

  /** "Delete last week's slides when I make new ones" is saved when it changes (W9 step 2). */
  public void setDeleteLastWeeks(boolean on) {
    if (!loaded || on == deleteLastWeeks) {
      return;
    }
    deleteLastWeeks = on;
    changed();
    save();
  }

  /** The theme applies at once and is saved (W9 step 4, R25). */
  public void setTheme(Theme chosen) {
    if (!loaded || chosen == theme) {
      return;
    }
    theme = Objects.requireNonNull(chosen, "theme");
    changed();
    listener.applyTheme(theme);
    save();
  }

  /** The name field as typed; saved when Settings closes (W9 step 3). */
  public void nameTyped(String typed) {
    name = typed == null ? "" : typed;
    changed();
  }

  /**
   * Close, or Escape: a name that is not empty and not the saved one is saved. An empty name keeps
   * the saved name. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
   */
  public void close() {
    String typed = name.strip();
    if (loaded && !typed.isEmpty() && !typed.equals(savedName)) {
      savedName = typed;
      nameToSave = Optional.of(typed);
      save();
    }
    mainWindow.stopWatchingReloadBlocked();
    listener.close();
  }

  /**
   * Reload all hymns (U5 W8): the question, then the full download off the Swing thread. Nothing
   * happens while the button is off or after Cancel. When every file has arrived, every hymn edit
   * is cleared and the line says so; a download that fails changes nothing (R15).
   */
  public void reloadAllHymns() {
    if (!state().reloadEnabled() || !listener.confirmReload()) {
      return;
    }
    reloading = true;
    reloadProgress = 0;
    reloadLine = "";
    changed();
    boolean started =
        work.run(
            TaskKind.HYMN_RELOAD,
            context -> {
              ReloadAllHymns.Result result =
                  reload.run(progress -> context.toUi(() -> reloadStep(progress)));
              if (result instanceof ReloadAllHymns.Result.Failed) {
                return new Reload(result, Optional.empty(), List.of());
              }
              return new Reload(result, readConfiguration(), library.cachedHymns());
            },
            new TaskListener<Reload>() {
              @Override
              public void succeeded(Reload done) {
                reloadEnded(done);
              }

              @Override
              public void failed(PortFailure failure) {
                reloadFailed(failure.kind());
              }
            });
    if (!started) {
      reloading = false;
      changed();
    }
  }

  /** What the reload left behind, read off the Swing thread. */
  private record Reload(
      ReloadAllHymns.Result result,
      Optional<ConfigurationSnapshot> configuration,
      List<Hymn> hymns) {}

  /**
   * The configuration of the new copy. When it cannot be read, the copy is still the new one, so
   * the edits are cleared all the same and the configuration in use stays.
   */
  private Optional<ConfigurationSnapshot> readConfiguration() {
    try {
      return Optional.of(configuration.load());
    } catch (PortFailure failure) {
      LOG.warn("configuration not read after reload {}", failure.code());
      return Optional.empty();
    }
  }

  private void reloadStep(double progress) {
    reloadProgress = progress;
    changed();
  }

  private void reloadEnded(Reload done) {
    if (done.result() instanceof ReloadAllHymns.Result.Failed failed) {
      reloadFailed(failed.kind());
      return;
    }
    mainWindow.hymnsReloaded(done.configuration(), done.hymns());
    reloading = false;
    reloadLine = text.get("settings.reloaded");
    changed();
  }

  private void reloadFailed(Kind kind) {
    reloading = false;
    // Closes the progress dialog before the message opens.
    changed();
    if (kind == Kind.ConnectionLost) {
      monitor.reportLost();
    }
    listener.showReloadFailed();
  }

  /**
   * Replace setup file: the chosen file goes through U2's checks off the Swing thread (W9 step 5).
   */
  public void replaceSetupFile(Path file) {
    if (busy) {
      return;
    }
    busy = true;
    changed();
    boolean started =
        work.run(
            TaskKind.SETUP_CHECK,
            context -> setup.acceptSetupFile(file),
            new TaskListener<SetupCheck>() {
              @Override
              public void succeeded(SetupCheck check) {
                busy = false;
                changed();
                listener.showReplaceResult(resultLine(check));
              }

              @Override
              public void failed(PortFailure failure) {
                busy = false;
                changed();
                if (failure.kind() == Kind.ConnectionLost) {
                  // The cover shows; the old setup file stays in use.
                  monitor.reportLost();
                  return;
                }
                listener.showReplaceResult(
                    switch (failure.kind()) {
                      case Malformed -> text.get("setup.notASetupFile");
                      case NeedsAppUpdate -> text.get("setup.tooNew");
                      default -> text.get("setup.failed");
                    });
              }
            });
    if (!started) {
      busy = false;
      changed();
    }
  }

  /** "✔ Setup file replaced.", or the plain reason of the first check that did not pass. */
  private String resultLine(SetupCheck check) {
    if (check.passed()) {
      return text.get("settings.setupReplaced");
    }
    if (check.scripture() != SetupCheck.Result.PASSED) {
      return checkLine(check.scripture(), "setup.scripture");
    }
    return checkLine(check.library(), "setup.library");
  }

  private String checkLine(SetupCheck.Result result, String part) {
    return switch (result) {
      case PASSED -> text.get(part + "Ready");
      case REJECTED -> text.get(part + "Rejected");
      case TIMED_OUT, FAILED -> text.get("setup.couldNotCheck");
    };
  }

  /**
   * Sign out of Google (W9 step 6): the saved sign-in is removed off the Swing thread, then
   * Settings closes and the sign-in-again step opens.
   */
  public void signOut() {
    if (busy) {
      return;
    }
    busy = true;
    changed();
    boolean started =
        work.run(
            TaskKind.SIGN_OUT,
            context -> {
              auth.signOut();
              return null;
            },
            new TaskListener<Object>() {
              @Override
              public void succeeded(Object ignored) {
                signedOut();
              }

              @Override
              public void failed(PortFailure failure) {
                // The sign-out is local; the sign-in that follows saves a new sign-in either way.
                signedOut();
              }
            });
    if (!started) {
      busy = false;
      changed();
    }
  }

  private void signedOut() {
    busy = false;
    changed();
    close();
    listener.openSignInAgain();
  }

  // Saving (D3).

  private void save() {
    if (work.isRunning(TaskKind.SETTINGS_SAVE)) {
      changedSinceSaveStarted = true;
      return;
    }
    Values values = new Values(deleteLastWeeks, theme, nameToSave);
    nameToSave = Optional.empty();
    work.run(
        TaskKind.SETTINGS_SAVE,
        context -> {
          settings.saveDeleteLastWeeks(values.deleteLastWeeks());
          settings.saveTheme(values.theme());
          if (values.name().isPresent()) {
            settings.saveName(values.name().get());
          }
          return null;
        },
        new TaskListener<Object>() {
          @Override
          public void succeeded(Object ignored) {
            saveEnded();
          }

          @Override
          public void failed(PortFailure failure) {
            // Only the error code is logged, never a value. PrivateFiles keeps the last good
            // settings.json, and the error dialog opens (NFR11.1; Changed 2026-12-25, Step 15).
            LOG.warn("settings not saved {}", failure.code());
            Throwable cause = failure.getCause() == null ? failure : failure.getCause();
            listener.showError(
                errors.unexpected(), errors.supportText(ErrorModel.UNEXPECTED, cause));
            saveEnded();
          }
        });
  }

  private void saveEnded() {
    if (changedSinceSaveStarted) {
      changedSinceSaveStarted = false;
      save();
    }
  }

  private void changed() {
    if (listener != null) {
      listener.changed(state());
    }
  }
}
