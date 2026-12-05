package autoppt.app;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.cover.ConnectionCover;
import autoppt.app.cover.CoverViewModel;
import autoppt.app.slice.SliceViewModel;
import autoppt.app.slice.SliceWindow;
import autoppt.app.startup.StartupScreen;
import autoppt.app.startup.StartupViewModel;
import autoppt.app.ui.UiText;
import autoppt.app.wizard.WizardViewModel;
import autoppt.app.wizard.WizardWindow;
import autoppt.app.work.BackgroundWork;
import autoppt.core.config.ConfigurationSnapshot;
import jakarta.inject.Inject;
import java.util.List;
import javax.swing.JFrame;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which screen shows when (functional-spec W1, W5, W6 step 9; frontend-components hierarchy): the
 * start-up screen, then the wizard or the slice window, the sign-in-again screen from the slice
 * window and back, and the connection cover over whichever window is open. The windows are built on
 * the Swing thread, and the connection monitor starts once start-up has opened a window. Swing
 * thread only.
 */
public final class ScreenFlow {

  private static final Logger LOG = LoggerFactory.getLogger(ScreenFlow.class);

  private final StartupViewModel startup;
  private final WizardViewModel wizard;
  private final SliceViewModel slice;
  private final CoverViewModel cover;
  private final ConnectionMonitor monitor;
  private final BackgroundWork work;
  private final UiText text;
  private StartupScreen startupScreen;
  private WizardWindow wizardWindow;
  private SliceWindow sliceWindow;
  private ConnectionCover coverView;
  private JFrame current;

  @Inject
  public ScreenFlow(
      StartupViewModel startup,
      WizardViewModel wizard,
      SliceViewModel slice,
      CoverViewModel cover,
      ConnectionMonitor monitor,
      BackgroundWork work,
      UiText text) {
    this.startup = startup;
    this.wizard = wizard;
    this.slice = slice;
    this.cover = cover;
    this.monitor = monitor;
    this.work = work;
    this.text = text;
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
          public void openSlice(ConfigurationSnapshot configuration, List<String> notes) {
            closeStartup();
            openSliceWindow(configuration, notes);
          }

          @Override
          public void quit() {
            ScreenFlow.this.quit();
          }
        });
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
        openSliceWindow(configuration, List.of());
      }

      @Override
      public void signedInAgain() {
        wizardWindow.close();
        wizardWindow = null;
        current = sliceWindow.frame();
        sliceWindow.show();
        slice.signedInAgain();
      }
    };
  }

  private void openWizardAt(int firstStep) {
    wizardWindow = new WizardWindow(wizard, text, this::quit);
    current = wizardWindow.frame();
    wizard.open(wizardListener(), firstStep);
    wizardWindow.show();
  }

  private void openSignInAgain() {
    wizardWindow = new WizardWindow(wizard, text, this::quit);
    sliceWindow.hide();
    current = wizardWindow.frame();
    wizard.openSignInAgain(wizardListener());
    wizardWindow.show();
  }

  private void openSliceWindow(ConfigurationSnapshot configuration, List<String> notes) {
    if (sliceWindow == null) {
      sliceWindow = new SliceWindow(slice, text, this::quit);
      sliceWindow.onOpenSignInAgain(this::openSignInAgain);
    }
    current = sliceWindow.frame();
    slice.open(sliceWindow, configuration, notes);
    sliceWindow.show();
  }

  /** Quit, or closing any window: a run's copy, if any, is left in progress (SM4). */
  public void quit() {
    LOG.info("app quit");
    monitor.stop();
    work.shutdown();
    System.exit(0);
  }
}
