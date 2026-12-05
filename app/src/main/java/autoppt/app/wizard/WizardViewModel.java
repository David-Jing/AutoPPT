package autoppt.app.wizard;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import autoppt.app.work.BackgroundWork;
import autoppt.app.work.BackgroundWork.TaskListener;
import autoppt.app.work.TaskKind;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.settings.UserSettings;
import autoppt.core.setup.SetupCheck;
import autoppt.core.setup.SetupService;
import autoppt.core.startup.SavedData;
import autoppt.core.startup.SavedDataReader;
import jakarta.inject.Inject;
import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * The first-start wizard and its sign-in-again variant (functional-spec SM2, W2 to W4; mockups M1
 * and M8b), with no Swing in it. Every port call (the setup checks, the sign-in, Cancel, the
 * download) and every file read or write runs as a {@link BackgroundWork} task, never on the UI
 * thread; the results come back on the UI thread. Every method runs on the UI thread.
 */
public final class WizardViewModel implements ConnectionMonitor.Listener {

  /** Step 3's sign-in. */
  public enum SignIn {
    IDLE,
    WAITING,
    SIGNED_IN
  }

  /** Step 4's states (4a, 4b, 4c). */
  public enum Library {
    DOWNLOADING,
    FAILED,
    READY
  }

  /**
   * What the wizard shows. An empty line is not shown.
   *
   * @param step 1 to 4
   * @param signInAgain the M8b variant: step 3 only, with its own line above the button
   */
  public record State(
      int step,
      boolean signInAgain,
      boolean loading,
      String scriptureLine,
      String libraryLine,
      String setupMessage,
      boolean checking,
      boolean deleteOffered,
      String deleteLine,
      String name,
      String nameMessage,
      SignIn signIn,
      String againLine,
      String signInLine,
      boolean cancelEnabled,
      Library library,
      double progress,
      String libraryMessage,
      boolean tryAgainShown,
      boolean backEnabled,
      boolean nextEnabled,
      boolean finishEnabled,
      boolean signInEnabled,
      boolean browseEnabled) {}

  /** The view and the screen flow, told on the UI thread. */
  public interface Listener {
    void changed(State state);

    /** Finish: the library is ready and the configuration is read; open the slice window. */
    void finished(ConfigurationSnapshot configuration);

    /** The sign-in-again variant succeeded and Next was chosen: return to the slice window. */
    void signedInAgain();
  }

  private record Loaded(SavedData data, String name) {}

  private final BackgroundWork work;
  private final SetupService setup;
  private final UserSettings settings;
  private final GoogleAuthPort auth;
  private final LibrarySyncPort library;
  private final Configuration configuration;
  private final SavedDataReader saved;
  private final ConnectionMonitor monitor;
  private final UiText text;

  private Listener listener;
  private int step = 1;
  private boolean signInAgain;
  private boolean loading;
  private boolean keysAccepted;
  private boolean checking;
  private String scriptureLine = "";
  private String libraryLine = "";
  private String setupMessage = "";
  private Path setupFile;
  private boolean deleteOffered;
  private String deleteLine = "";
  private String name = "";
  private String savedName = "";
  private String nameMessage = "";
  private SignIn signIn = SignIn.IDLE;
  private boolean cancelling;
  private String signInLine = "";
  private boolean cacheComplete;
  private Library libraryState = Library.DOWNLOADING;
  private double progress;
  private String libraryMessage = "";
  private boolean tryAgainShown;
  private boolean restartWhenRestored;

  @Inject
  public WizardViewModel(
      BackgroundWork work,
      SetupService setup,
      UserSettings settings,
      GoogleAuthPort auth,
      LibrarySyncPort library,
      Configuration configuration,
      SavedDataReader saved,
      ConnectionMonitor monitor,
      UiText text) {
    this.work = work;
    this.setup = setup;
    this.settings = settings;
    this.auth = auth;
    this.library = library;
    this.configuration = configuration;
    this.saved = saved;
    this.monitor = monitor;
    this.text = text;
    monitor.addListener(this);
  }

  /**
   * Opens the wizard at its first missing step (Q2, R7), keeping what is saved and showing it
   * filled in.
   */
  public void open(Listener viewListener, int firstStep) {
    open(viewListener, firstStep, false);
  }

  /** Opens the sign-in-again variant (M8b): step 3 only, the keys and name being saved. */
  public void openSignInAgain(Listener viewListener) {
    open(viewListener, 3, true);
  }

  private void open(Listener viewListener, int firstStep, boolean variant) {
    if (firstStep < 1 || firstStep > 4) {
      throw new IllegalArgumentException("wizard step " + firstStep);
    }
    this.listener = Objects.requireNonNull(viewListener, "listener");
    reset();
    signInAgain = variant;
    step = firstStep;
    loading = true;
    changed();
    background(
        TaskKind.LOAD,
        context -> new Loaded(saved.read(), settings.name().orElse("")),
        loaded -> {
          loading = false;
          keysAccepted = loaded.data().keys();
          if (keysAccepted) {
            scriptureLine = text.get("setup.scriptureReady");
            libraryLine = text.get("setup.libraryReady");
          }
          savedName = loaded.name();
          name = loaded.name();
          signIn = loaded.data().signedIn() && !variant ? SignIn.SIGNED_IN : SignIn.IDLE;
          if (signIn == SignIn.SIGNED_IN) {
            signInLine = text.get("signIn.done");
          }
          cacheComplete = loaded.data().cacheComplete();
          if (step == 4) {
            enterLibraryStep();
          }
          changed();
        },
        failure -> {
          loading = false;
          changed();
        });
  }

  private void reset() {
    keysAccepted = false;
    checking = false;
    scriptureLine = "";
    libraryLine = "";
    setupMessage = "";
    setupFile = null;
    deleteOffered = false;
    deleteLine = "";
    nameMessage = "";
    signIn = SignIn.IDLE;
    cancelling = false;
    signInLine = "";
    libraryState = Library.DOWNLOADING;
    progress = 0;
    libraryMessage = "";
    tryAgainShown = false;
    restartWhenRestored = false;
  }

  public State state() {
    boolean waiting = signIn == SignIn.WAITING;
    boolean back =
        switch (step) {
          case 2 -> !loading;
          case 3 -> !signInAgain && !waiting && !loading;
          case 4 -> libraryState != Library.DOWNLOADING && !loading;
          default -> false;
        };
    boolean next =
        switch (step) {
          case 1 -> keysAccepted && !checking && !loading;
          case 2 -> !name.isBlank() && !loading;
          case 3 -> signIn == SignIn.SIGNED_IN && !loading;
          default -> false;
        };
    return new State(
        step,
        signInAgain,
        loading,
        scriptureLine,
        libraryLine,
        setupMessage,
        checking,
        deleteOffered,
        deleteLine,
        name,
        nameMessage,
        signIn,
        signInAgain ? text.get("signIn.again") : "",
        signInLine,
        waiting && !cancelling,
        libraryState,
        progress,
        libraryMessage,
        tryAgainShown,
        back,
        next,
        step == 4 && libraryState == Library.READY && !loading,
        step == 3 && !waiting && signIn != SignIn.SIGNED_IN && !loading,
        step == 1 && !checking && !loading);
  }

  // Step 1: the setup file (W2).

  /** A setup file was dropped in or picked with Browse. */
  public void setupFileChosen(Path file) {
    if (step != 1 || checking) {
      return;
    }
    checking = true;
    keysAccepted = false;
    deleteOffered = false;
    deleteLine = "";
    setupMessage = "";
    scriptureLine = "";
    libraryLine = "";
    changed();
    background(
        TaskKind.SETUP_CHECK,
        context -> setup.acceptSetupFile(file),
        check -> {
          checking = false;
          scriptureLine = checkLine(check.scripture(), "setup.scripture");
          libraryLine = checkLine(check.library(), "setup.library");
          if (check.passed()) {
            keysAccepted = true;
            setupFile = file;
            deleteOffered = true;
          }
          changed();
        },
        failure -> {
          checking = false;
          if (failure.kind() == Kind.ConnectionLost) {
            monitor.reportLost();
          } else {
            setupMessage =
                switch (failure.kind()) {
                  case Malformed -> text.get("setup.notASetupFile");
                  case NeedsAppUpdate -> text.get("setup.tooNew");
                  default -> text.get("setup.failed");
                };
          }
          changed();
        });
  }

  private String checkLine(SetupCheck.Result result, String part) {
    return switch (result) {
      case PASSED -> text.get(part + "Ready");
      case REJECTED -> text.get(part + "Rejected");
      case TIMED_OUT, FAILED -> text.get("setup.couldNotCheck");
    };
  }

  /** Delete the setup file now (R11): a permanent delete, never to the Trash. */
  public void deleteSetupFile() {
    if (!deleteOffered || setupFile == null) {
      return;
    }
    Path file = setupFile;
    background(
        TaskKind.SAVE,
        context -> {
          setup.deleteSetupFile(file);
          return null;
        },
        ignored -> {
          deleteOffered = false;
          setupFile = null;
          deleteLine = text.get("setup.deleted");
          changed();
        },
        failure -> {
          deleteLine = text.get("setup.notDeleted");
          changed();
        });
  }

  // Step 2: the name (W3 step 1).

  public void nameChanged(String typed) {
    name = typed == null ? "" : typed;
    nameMessage = "";
    changed();
  }

  // Step 3: Google sign-in (W3 steps 2 to 6).

  /** Sign in with Google: opens the browser and waits, off the UI thread. */
  public void signIn() {
    if (step != 3 || signIn == SignIn.WAITING) {
      return;
    }
    signIn = SignIn.WAITING;
    cancelling = false;
    signInLine = text.get("signIn.waiting");
    changed();
    background(
        TaskKind.SIGN_IN,
        context -> auth.signIn(),
        result -> {
          cancelling = false;
          switch (result) {
            case SIGNED_IN -> {
              signIn = SignIn.SIGNED_IN;
              signInLine = text.get("signIn.done");
            }
            case CANCELLED -> {
              signIn = SignIn.IDLE;
              signInLine = text.get("signIn.cancelled");
            }
            case MISSING_ACCESS -> {
              signIn = SignIn.IDLE;
              signInLine = text.get("signIn.missingAccess");
            }
          }
          changed();
        },
        failure -> {
          cancelling = false;
          signIn = SignIn.IDLE;
          switch (failure.kind()) {
            case ConnectionLost -> {
              signInLine = "";
              monitor.reportLost();
            }
            case KeyRejected -> signInLine = text.get("signIn.keyRejected");
            default -> signInLine = text.get("signIn.failed");
          }
          changed();
        });
  }

  /**
   * Cancel while waiting: ends the wait at once as {@code CANCELLED} (W3 step 2). The call is cheap
   * and local, but it still runs as a task so no port call is made on the UI thread.
   */
  public void cancelSignIn() {
    if (signIn != SignIn.WAITING || cancelling) {
      return;
    }
    cancelling = true;
    changed();
    background(
        TaskKind.CANCEL_SIGN_IN,
        context -> {
          auth.cancelSignIn();
          return null;
        },
        ignored -> {},
        failure -> {
          cancelling = false;
          changed();
        });
  }

  // Step 4: the library (W4).

  /** Try again on step 4b restarts the download. */
  public void tryAgain() {
    if (step == 4 && libraryState == Library.FAILED && tryAgainShown) {
      startDownload();
    }
  }

  private void enterLibraryStep() {
    step = 4;
    if (cacheComplete) {
      libraryState = Library.READY;
      libraryMessage = text.get("library.ready");
      tryAgainShown = false;
    } else {
      startDownload();
    }
  }

  private void startDownload() {
    libraryState = Library.DOWNLOADING;
    progress = 0;
    libraryMessage = text.get("library.downloading");
    tryAgainShown = false;
    restartWhenRestored = false;
    changed();
    background(
        TaskKind.DOWNLOAD,
        context -> {
          library.firstDownload(fraction -> context.toUi(() -> showProgress(fraction)));
          return null;
        },
        ignored -> {
          cacheComplete = true;
          libraryState = Library.READY;
          libraryMessage = text.get("library.ready");
          changed();
        },
        this::downloadFailed);
  }

  private void showProgress(double fraction) {
    if (libraryState == Library.DOWNLOADING) {
      progress = Math.max(0, Math.min(1, fraction));
      changed();
    }
  }

  private void downloadFailed(PortFailure failure) {
    if (failure.kind() == Kind.ConnectionLost) {
      // The cover shows; when it closes, the download restarts by itself (W4 step 3).
      restartWhenRestored = true;
      monitor.reportLost();
      return;
    }
    libraryState = Library.FAILED;
    tryAgainShown = failure.kind() != Kind.NeedsAppUpdate;
    libraryMessage =
        switch (failure.kind()) {
          case TimedOut -> text.get("library.tooLong");
          case KeyRejected -> text.get("library.keyRejected");
          case NeedsAppUpdate -> text.get("startup.updateRequired");
          default -> text.get("library.couldNotGet");
        };
    changed();
  }

  // Back, Next and Finish.

  public void back() {
    if (!state().backEnabled()) {
      return;
    }
    step--;
    changed();
  }

  public void next() {
    State now = state();
    if (!now.nextEnabled()) {
      return;
    }
    switch (step) {
      case 1 -> {
        step = 2;
        changed();
      }
      case 2 -> saveNameThenSignIn();
      case 3 -> {
        if (signInAgain) {
          listener.signedInAgain();
        } else {
          enterLibraryStep();
          changed();
        }
      }
      default -> {}
    }
  }

  private void saveNameThenSignIn() {
    String typed = name.strip();
    if (typed.equals(savedName)) {
      step = 3;
      changed();
      return;
    }
    loading = true;
    changed();
    background(
        TaskKind.SAVE,
        context -> {
          settings.saveName(typed);
          return null;
        },
        ignored -> {
          loading = false;
          savedName = typed;
          step = 3;
          changed();
        },
        failure -> {
          loading = false;
          nameMessage = text.get("name.notSaved");
          changed();
        });
  }

  /** Finish: reads the configuration from the new cache, then opens the slice window. */
  public void finish() {
    if (!state().finishEnabled()) {
      return;
    }
    loading = true;
    changed();
    background(
        TaskKind.LOAD,
        context -> configuration.load(),
        snapshot -> {
          loading = false;
          changed();
          listener.finished(snapshot);
        },
        failure -> {
          loading = false;
          libraryState = Library.FAILED;
          tryAgainShown = false;
          libraryMessage = text.get("startup.updateRequired");
          changed();
        });
  }

  // The connection cover (W5).

  @Override
  public void lost() {
    // The step and what was typed stay as they are (FR1.6).
  }

  @Override
  public void restored() {
    if (restartWhenRestored && step == 4) {
      startDownload();
    }
  }

  private <T> void background(
      TaskKind kind,
      BackgroundWork.Task<T> task,
      Consumer<T> onSuccess,
      Consumer<PortFailure> onFailure) {
    boolean started =
        work.run(
            kind,
            task,
            new TaskListener<T>() {
              @Override
              public void succeeded(T result) {
                onSuccess.accept(result);
              }

              @Override
              public void failed(PortFailure failure) {
                onFailure.accept(failure);
              }
            });
    if (!started) {
      onFailure.accept(new PortFailure(Kind.Unexpected, "TASK_" + kind + "_BUSY"));
    }
  }

  private void changed() {
    if (listener != null) {
      listener.changed(state());
    }
  }
}
