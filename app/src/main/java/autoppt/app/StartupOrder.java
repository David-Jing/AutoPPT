package autoppt.app;

import autoppt.app.log.SafeUncaughtExceptionHandler;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import org.slf4j.Logger;

/**
 * The steps of start that come before logging (security-design S1, S3; review R8-01). Logback makes
 * its log file, and with it the logs folder, when the first logger is created, so the owner-only
 * folders are made first: otherwise a first launch could leave the logs folder with ordinary
 * access. Also the theme read before the first window. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 10-11.
 */
final class StartupOrder {

  /** Says nothing: used until logging exists, so nothing is ever printed to the console. */
  static final Thread.UncaughtExceptionHandler SILENT = (thread, throwable) -> {};

  private StartupOrder() {}

  /**
   * Sets the redactor, makes the owner-only app-data, library and logs folders, and only then
   * creates the first logger and the logging uncaught-exception handler. Returns the app's logger.
   * When the folders cannot be made it throws before any logger exists.
   */
  static Logger prepare(
      Redactor redactor,
      PrivateFiles files,
      Function<String, Logger> loggers,
      Consumer<Thread.UncaughtExceptionHandler> installHandler)
      throws IOException {
    Objects.requireNonNull(redactor, "redactor");
    RedactorHolder.set(redactor);
    files.createFolders();
    installHandler.accept(new SafeUncaughtExceptionHandler(loggers.apply("autoppt.app.uncaught")));
    return loggers.apply(Main.class.getName());
  }

  /**
   * The theme of the first windows, the start-up screen and the wizard: the saved one, or light
   * when none is saved or the settings cannot be read. A small local read of settings.json; only
   * the class of a failure is logged. Added 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback 10-11.
   */
  static Theme startTheme(UserSettings settings, Logger log) {
    try {
      return settings.theme();
    } catch (RuntimeException e) {
      log.warn("app theme not read class={}", e.getClass().getName());
      return Theme.LIGHT;
    }
  }
}
