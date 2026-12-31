package autoppt.app;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.cover.ConnectionCover;
import autoppt.app.cover.CoverViewModel;
import autoppt.app.dialogs.ConfirmDialog;
import autoppt.app.dialogs.ErrorDialog;
import autoppt.app.dialogs.HymnDialogs;
import autoppt.app.dialogs.HymnProblemDialog;
import autoppt.app.dialogs.LibraryDownloadDialog;
import autoppt.app.dialogs.LinkAddressDialog;
import autoppt.app.dialogs.PasteItemsDialog;
import autoppt.app.dialogs.ProgressDialog;
import autoppt.app.dialogs.QuitDuringRunDialog;
import autoppt.app.dialogs.ServiceRecoveredDialog;
import autoppt.app.dialogs.SettingsDialog;
import autoppt.app.editor.EditorPanel;
import autoppt.app.editor.ScheduleRolesViewModel;
import autoppt.app.main.MainWindow;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.settings.SettingsViewModel;
import autoppt.app.startup.StartupScreen;
import autoppt.app.startup.StartupViewModel;
import autoppt.app.ui.Desktops;
import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.app.wizard.WizardViewModel;
import autoppt.app.wizard.WizardWindow;
import autoppt.app.work.BackgroundWork;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.errors.ErrorModel;
import autoppt.core.files.AppDataLocation;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import jakarta.inject.Inject;
import java.awt.Desktop;
import java.awt.Window;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which screen shows when (functional-spec W1, W5 step 4, W9 step 6, R31; frontend-components
 * hierarchy): the start-up screen, then the wizard or the main window, the sign-in-again step from
 * the main window and back, the main window's dialogs, and the connection cover over whichever
 * window is open. The connection monitor starts once start-up has opened a window. Every way of
 * quitting while the main window is open (its close button, Cmd+Q, Quit on the cover, closing the
 * sign-in-again step) goes through the main window's closing steps (D3), so the service and the
 * window's place are saved first. Swing thread only. (Changed 2026-12-25, u4-service-builder
 * code-generation, Step 18: the main window replaces U2's slice window.) Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 4.
 */
public final class ScreenFlow {

  private static final Logger LOG = LoggerFactory.getLogger(ScreenFlow.class);

  private final StartupViewModel startup;
  private final WizardViewModel wizard;
  private final MainWindowViewModel main;
  private final SettingsViewModel settings;
  private final ScheduleRolesViewModel scheduleRoles;
  private final CoverViewModel cover;
  private final ConnectionMonitor monitor;
  private final BackgroundWork work;
  private final UiText text;
  private final Path logsFolder;
  private StartupScreen startupScreen;
  private WizardWindow wizardWindow;
  private MainWindow mainWindow;
  private EditorPanel editors;
  private LibraryDownloadDialog download;
  private Window settingsWindow;
  private ConnectionCover coverView;
  private JFrame current;

  @Inject
  public ScreenFlow(
      StartupViewModel startup,
      WizardViewModel wizard,
      MainWindowViewModel main,
      SettingsViewModel settings,
      ScheduleRolesViewModel scheduleRoles,
      CoverViewModel cover,
      ConnectionMonitor monitor,
      BackgroundWork work,
      UiText text,
      AppDataLocation location) {
    this.startup = startup;
    this.wizard = wizard;
    this.main = main;
    this.settings = settings;
    this.scheduleRoles = scheduleRoles;
    this.cover = cover;
    this.monitor = monitor;
    this.work = work;
    this.text = text;
    this.logsFolder = location.logsFolder();
  }

  /** Opens the start-up screen and runs start-up (W1 step 2). */
  public void start() {
    startupScreen = new StartupScreen(startup, text);
    coverView = new ConnectionCover(cover, text);
    cover.setListener(
        new CoverViewModel.Listener() {
          @Override
          public void changed(CoverViewModel.State state) {
            coverView.render(state, current);
          }

          @Override
          public void quit() {
            ScreenFlow.this.quit();
          }
        });
    onSystemQuit();
    startupScreen.show();
    startup.start(
        new StartupViewModel.Listener() {
          @Override
          public void changed(StartupViewModel.State state) {
            startupScreen.render(state);
          }

          @Override
          public void openWizard(int firstStep) {
            closeStartup();
            openWizardAt(firstStep);
          }

          @Override
          public void openMainWindow(ConfigurationSnapshot configuration, List<String> notes) {
            closeStartup();
            ScreenFlow.this.openMainWindow(configuration, notes);
          }

          @Override
          public void openLink(URI link) {
            Desktops.browse(link);
          }

          @Override
          public void quit() {
            ScreenFlow.this.quit();
          }
        });
  }

  /** Cmd+Q on macOS asks first, as closing the window does (R31). */
  private void onSystemQuit() {
    if (Desktop.isDesktopSupported()
        && Desktop.getDesktop().isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
      Desktop.getDesktop()
          .setQuitHandler(
              (event, response) -> {
                // The app quits by itself once the closing saves are done.
                response.cancelQuit();
                SwingUtilities.invokeLater(this::quit);
              });
    }
  }

  private void closeStartup() {
    startupScreen.close();
    monitor.start();
  }

  private WizardViewModel.Listener wizardListener() {
    return new WizardViewModel.Listener() {
      @Override
      public void changed(WizardViewModel.State state) {
        wizardWindow.render(state);
      }

      @Override
      public void finished(ConfigurationSnapshot configuration) {
        wizardWindow.close();
        wizardWindow = null;
        openMainWindow(configuration, List.of());
      }

      @Override
      public void signedInAgain() {
        // Back to the main window with the service as it was (W9 step 6, AC15.3.2).
        wizardWindow.close();
        wizardWindow = null;
        current = mainWindow.frame();
        main.signedInAgain();
        mainWindow.show();
      }
    };
  }

  private void openWizardAt(int firstStep) {
    wizardWindow = new WizardWindow(wizard, text, this::quit);
    current = wizardWindow.frame();
    wizard.open(wizardListener(), firstStep);
    wizardWindow.show();
  }

  /** The sign-in-again step (M8b), after the sign-out is done. */
  private void openSignInAgain() {
    wizardWindow = new WizardWindow(wizard, text, this::quit);
    mainWindow.frame().setVisible(false);
    current = wizardWindow.frame();
    wizard.openSignInAgain(wizardListener());
    wizardWindow.show();
  }

  /**
   * The main window (W1). It is shown once the service and the settings are read, with the saved
   * theme and at its saved place. The bottom bar shows one note; when start-up has several, the
   * last one wins, as later notes do (frontend-components MainWindow).
   */
  private void openMainWindow(ConfigurationSnapshot configuration, List<String> notes) {
    if (mainWindow != null) {
      current = mainWindow.frame();
      mainWindow.show();
      return;
    }
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11: the editors
    // also get the "Edit all…" dialog (Changed 2026-12-26, u4-service-builder code-generation, Step
    // 20 feedback 15-20: it was "Paste several…").
    editors =
        new EditorPanel(
            main,
            text,
            scheduleRoles,
            new LinkAddressDialog(text),
            new PasteItemsDialog(text),
            new HymnDialogs(text));
    mainWindow =
        new MainWindow(
            main,
            text,
            editors,
            new MainWindow.Actions() {
              @Override
              public void newService() {
                if (ConfirmDialog.confirmNewService(mainWindow.frame(), text)) {
                  main.newService();
                }
              }

              @Override
              public void settings() {
                openSettings();
              }

              @Override
              public void close() {
                closeMainWindow();
              }
            });
    download = new LibraryDownloadDialog(this::downloadOwner, text);
    Optional<String> note = notes.isEmpty() ? Optional.empty() : Optional.of(notes.getLast());
    main.open(mainListener(), configuration, note);
    // The schedule's roles are read now, so its editor opens ready. Added 2026-12-26,
    // u4-service-builder code-generation, Step 20 feedback 22.
    scheduleRoles.preload(main.templateId().orElse(""));
  }

  private MainWindowViewModel.Listener mainListener() {
    return new MainWindowViewModel.Listener() {
      @Override
      public void changed(MainWindowViewModel.State state) {
        mainWindow.changed(state);
        download.update(state.downloading(), state.downloadProgress());
      }

      @Override
      public void showError(ErrorModel.Problem problem, String supportText) {
        ErrorDialog.show(mainWindow.frame(), problem, supportText, text, logsFolder);
      }

      @Override
      public void openProgress(ProgressViewModel progress) {
        new ProgressDialog(mainWindow.frame(), progress, text, logsFolder).show();
      }

      @Override
      public void openLink(URI link) {
        Desktops.browse(link);
      }

      @Override
      public void openSignInAgain() {
        ScreenFlow.this.openSignInAgain();
      }

      @Override
      public void place(Theme theme, Optional<WindowBounds> bounds) {
        // W1 steps 4 and 5: the saved theme, then the saved place, then the window shows.
        Themes.apply(theme);
        mainWindow.place(bounds);
        current = mainWindow.frame();
        mainWindow.show();
      }

      // Added 2026-12-26, u4-service-builder code-generation, review-02 answers.
      @Override
      public void showServiceRecovered(String line) {
        ServiceRecoveredDialog.show(mainWindow.frame(), line, text);
      }

      // Added 2026-12-30, u5-hymns-and-sharing code-generation, Steps 14 and 16.
      @Override
      public void showHymnProblem(MainWindowViewModel.HymnProblem problem) {
        boolean check = HymnProblemDialog.show(mainWindow.frame(), text, problem);
        editors.focusAfterHymnProblem(problem.row(), problem.kind());
        if (check) {
          main.checkForUpdatesFromProblem();
        }
      }
    };
  }

  /** Settings (W9): a modal dialog over the main window. */
  private void openSettings() {
    SettingsDialog dialog =
        new SettingsDialog(
            mainWindow.frame(), settings, main, text, logsFolder, this::openSignInAgain);
    settingsWindow = dialog.window();
    dialog.open();
  }

  /**
   * The full download shows over Settings while it is open, else over the main window. Added
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 4.
   */
  private Window downloadOwner() {
    return settingsWindow != null && settingsWindow.isShowing()
        ? settingsWindow
        : mainWindow.frame();
  }

  /**
   * The main window's closing steps (W5 step 4, D3, R31): during a run the quit question, with Keep
   * making slides the default; then the final service save, the settings save with the window's
   * place, and the quit.
   */
  private void closeMainWindow() {
    main.close(
        mainWindow.bounds(),
        new MainWindowViewModel.Closing() {
          @Override
          public boolean quitAnyway() {
            return QuitDuringRunDialog.quitAnyway(current, text);
          }

          @Override
          public void quit() {
            mainWindow.dispose();
            exit();
          }
        });
  }

  /** Quit, or closing any window: through the main window's closing steps once it is open. */
  public void quit() {
    if (mainWindow != null) {
      closeMainWindow();
      return;
    }
    exit();
  }

  /** A run's copy, if any, is left in progress for the next finished run (SM4, FR12.5). */
  private void exit() {
    LOG.info("app quit");
    monitor.stop();
    work.shutdown();
    System.exit(0);
  }
}
