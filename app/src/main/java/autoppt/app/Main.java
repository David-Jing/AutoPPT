package autoppt.app;

import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.app.work.UiThread;
import autoppt.core.config.DevConfigFolder;
import autoppt.core.config.DevConfigProblem;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.LogRef;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.log.SafeThrowableFormatter;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.secrets.SecretStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import com.formdev.flatlaf.FlatLightLaf;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.awt.GraphicsEnvironment;
import java.io.IOException;
import java.util.Optional;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.bridge.SLF4JBridgeHandler;

/**
 * Starts the app (functional-spec W1 step 1; security-design S3, S7; performance-design D6). The
 * order matters:
 *
 * <ol>
 *   <li>a silent default uncaught-exception handler is set, so nothing is printed to the console;
 *   <li>the one {@link Redactor} is put in {@link RedactorHolder} before anything logs;
 *   <li>the owner-only app-data, library and logs folders are made, before the first logger, so
 *       Logback never makes the logs folder itself (review R8-01); if they cannot be made the app
 *       exits with nothing written or printed;
 *   <li>the first logger starts Logback, and the logging uncaught-exception handler replaces the
 *       silent one ({@link StartupOrder});
 *   <li>the single-copy lock is taken, or "AutoPPT is already open" shows and this copy exits;
 *   <li>stale temporary files are deleted, only now that the lock is held;
 *   <li>secrets.json is loaded, which registers every value with the redactor, before any call that
 *       uses a key;
 *   <li>the {@code java.util.logging} bridge is installed;
 *   <li>when the developer's {@code autoppt.dev.configDir} names a folder, one WARN names it and
 *       its configuration files are checked; a problem shows its message and the app exits (added
 *       2026-12-05, docs/layout-calibration.md);
 *   <li>the one injector is built;
 *   <li>the saved theme is read from settings.json, light when there is none, and the screens start
 *       on the Swing thread with it (Changed 2026-12-25, u4-service-builder code-generation, Step
 *       20 feedback 10-11).
 * </ol>
 *
 * Logback configures itself through {@code AutoPptLogConfigurator} when the first logger exists.
 */
public final class Main {

  /** Held for the life of the process; the operating system releases it when the process ends. */
  private static volatile SingleInstanceGuard.Held heldLock;

  private Main() {}

  public static void main(String[] args) {
    // Until logging exists an uncaught exception is dropped, never printed to the console.
    Thread.setDefaultUncaughtExceptionHandler(StartupOrder.SILENT);
    Redactor redactor = new Redactor();
    AppDataLocation location = AppDataLocation.forThisSystem();
    PlatformPermissions permissions = PlatformPermissions.forThisSystem();
    PrivateFiles files = new PrivateFiles(location, permissions);
    Logger log;
    try {
      log =
          StartupOrder.prepare(
              redactor,
              files,
              LoggerFactory::getLogger,
              Thread::setDefaultUncaughtExceptionHandler);
    } catch (IOException | RuntimeException e) {
      // No logger exists yet, and starting one now could make the logs folder with ordinary
      // access, so the app exits with nothing written or printed.
      System.exit(1);
      return;
    }
    log.info("app start version={}", AppInfo.VERSION);

    try {
      Optional<SingleInstanceGuard.Held> lock =
          new SingleInstanceGuard(permissions).tryAcquire(location.lockFile());
      if (lock.isEmpty()) {
        log.info("app already open; this copy exits");
        showAlreadyOpen();
        return;
      }
      heldLock = lock.get();
      int stale = files.cleanStaleTemporaryFiles();
      log.info("app stale temporary files removed count={}", stale);
    } catch (IOException e) {
      log.error("app start failed\n{}", new SafeThrowableFormatter().format(e));
      System.exit(1);
      return;
    }

    SecretStore secrets = new FileSecretStore(location, files, redactor);
    log.info("app secret store loaded present={}", secrets.load().isPresent());
    // java.util.logging goes into the same redacted log file: the JDK's console handler is removed
    // first (security-design S3).
    SLF4JBridgeHandler.removeHandlersForRootLogger();
    SLF4JBridgeHandler.install();

    Optional<DevConfigFolder> devConfig;
    try {
      devConfig =
          DevConfigFolder.open(
              System.getProperty(DevConfigFolder.PROPERTY),
              (level, line) -> log.atLevel(level).log("{}", line));
    } catch (DevConfigProblem problem) {
      log.error("app dev config failed reason={}", LogRef.quoted(problem.getMessage()));
      showDevConfigProblem(problem.getMessage());
      System.exit(1);
      return;
    }

    Injector injector =
        Guice.createInjector(
            new AppModule(location, files, redactor, secrets, UiThread.swing(), devConfig));
    // The saved theme, read here off the Swing thread, so the start-up screen and the wizard use
    // it too (Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11).
    Theme theme = StartupOrder.startTheme(injector.getInstance(UserSettings.class), log);
    SwingUtilities.invokeLater(
        () -> {
          Themes.apply(theme);
          injector.getInstance(ScreenFlow.class).start();
        });
  }

  /** The developer's configuration folder cannot be used: its plain message, then exit. */
  private static void showDevConfigProblem(String message) {
    if (GraphicsEnvironment.isHeadless()) {
      return;
    }
    UiText text = new UiText();
    try {
      SwingUtilities.invokeAndWait(
          () -> {
            FlatLightLaf.setup();
            JOptionPane.showMessageDialog(
                null,
                text.get("devConfig.failed", message),
                text.get("app.title"),
                JOptionPane.ERROR_MESSAGE);
          });
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } catch (java.lang.reflect.InvocationTargetException e) {
      LoggerFactory.getLogger(Main.class)
          .warn("dev config message failed\n{}", new SafeThrowableFormatter().format(e));
    }
  }

  /** M8a: OK is the only button and the default; Enter and Escape both close it. */
  private static void showAlreadyOpen() {
    if (GraphicsEnvironment.isHeadless()) {
      return;
    }
    UiText text = new UiText();
    try {
      SwingUtilities.invokeAndWait(
          () -> {
            FlatLightLaf.setup();
            JOptionPane.showMessageDialog(
                null,
                text.get("alreadyOpen.message"),
                text.get("app.title"),
                JOptionPane.INFORMATION_MESSAGE);
          });
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } catch (java.lang.reflect.InvocationTargetException e) {
      LoggerFactory.getLogger(Main.class)
          .warn("already-open message failed\n{}", new SafeThrowableFormatter().format(e));
    }
    System.exit(0);
  }
}
