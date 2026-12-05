package autoppt.app;

import autoppt.app.log.JulBridge;
import autoppt.app.ui.UiText;
import autoppt.app.work.UiThread;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.log.SafeThrowableFormatter;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.secrets.SecretStore;
import autoppt.core.time.TimeLimits;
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
 *   <li>the one injector is built with {@link TimeLimits#standard()};
 *   <li>the screens start on the Swing thread with FlatLaf's light theme.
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
    JulBridge.install();

    Injector injector =
        Guice.createInjector(
            new AppModule(
                location, files, redactor, secrets, TimeLimits.standard(), UiThread.swing()));
    SwingUtilities.invokeLater(
        () -> {
          FlatLightLaf.setup();
          injector.getInstance(ScreenFlow.class).start();
        });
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
