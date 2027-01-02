package autoppt.app.check;

import autoppt.app.AppModule;
import autoppt.app.log.SafeUncaughtExceptionHandler;
import autoppt.app.ui.UiText;
import autoppt.app.work.UiThread;
import autoppt.core.check.CheckReport;
import autoppt.core.check.Problem;
import autoppt.core.check.TemplateChecker;
import autoppt.core.config.ConfigSource;
import autoppt.core.config.Configuration;
import autoppt.core.config.ConfigurationSnapshot;
import autoppt.core.config.DevConfigFolder;
import autoppt.core.config.DevConfigProblem;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.Secrets;
import com.google.inject.Guice;
import com.google.inject.Injector;
import com.google.inject.Module;
import com.google.inject.util.Modules;
import java.io.IOException;
import java.io.PrintStream;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.bridge.SLF4JBridgeHandler;

/**
 * Check template, the developer's command that compares the slide template with the configuration
 * and reports every mistake. Only the Gradle task {@code checkTemplate} runs it; the app operators
 * get never does.
 *
 * <p>It starts as {@code Main} does, in the same order and through the same calls: a silent
 * uncaught-exception handler; the redactor before anything logs; the owner-only folders before the
 * first logger; secrets.json, which registers every value with the redactor; the {@code
 * java.util.logging} bridge; the developer's configuration folder; the one injector. It takes no
 * single-copy lock, deletes no temporary file and starts no screen, so it runs beside the app and
 * changes none of its files. It has no logger field: the first logger must come after the folders
 * are made.
 */
public final class CheckTemplateMain {

  /** The JVM property that names the template; the Gradle task sets it from -PtemplateId. */
  public static final String TEMPLATE_ID_PROPERTY = "autoppt.check.templateId";

  /** The exit codes. */
  static final int PASSED = 0;

  static final int PROBLEMS = 1;
  static final int COULD_NOT_RUN = 2;

  private CheckTemplateMain() {}

  public static void main(String[] args) {
    System.exit(
        run(
            AppDataLocation.forThisSystem(),
            System.getProperties(),
            System.out,
            Modules.EMPTY_MODULE));
  }

  /**
   * One run of the check; returns the exit code.
   *
   * @param location the app-data folder
   * @param properties where the template id and the developer's configuration folder are read
   * @param out where the report and every line for the developer go
   * @param overrides bindings that replace the app's own, so a test puts in a fake template reader
   */
  static int run(
      AppDataLocation location, Properties properties, PrintStream out, Module overrides) {
    // Until logging exists an uncaught exception is dropped, never printed to the console.
    Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {});
    Redactor redactor = new Redactor();
    RedactorHolder.set(redactor);
    UiText text = new UiText();
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    try {
      files.createFolders();
    } catch (IOException | RuntimeException e) {
      // No logger exists yet, and starting one now could make the logs folder with ordinary access.
      out.println(text.get("check.unexpected"));
      return COULD_NOT_RUN;
    }
    Thread.setDefaultUncaughtExceptionHandler(
        new SafeUncaughtExceptionHandler(LoggerFactory.getLogger("autoppt.app.uncaught")));
    Logger log = LoggerFactory.getLogger(CheckTemplateMain.class);
    try {
      String templateId = properties.getProperty(TEMPLATE_ID_PROPERTY, "").strip();
      if (templateId.isEmpty()) {
        return couldNotRun(log, out, "no template id", text.get("check.noId"));
      }
      SecretStore secrets = new FileSecretStore(location, files, redactor);
      // Before the configuration is read, so a computer never set up gets this line.
      if (secrets.load().flatMap(Secrets::googleRefreshToken).isEmpty()) {
        return couldNotRun(log, out, "no sign-in", text.get("check.signInFirst"));
      }
      // java.util.logging goes into the same redacted log file, never to the terminal.
      SLF4JBridgeHandler.removeHandlersForRootLogger();
      SLF4JBridgeHandler.install();

      Optional<DevConfigFolder> devConfig;
      try {
        devConfig =
            DevConfigFolder.open(
                properties.getProperty(DevConfigFolder.PROPERTY),
                (level, line) -> log.atLevel(level).log("{}", line));
      } catch (DevConfigProblem problem) {
        return couldNotRun(log, out, "developer folder", problem.getMessage());
      }
      Injector injector =
          Guice.createInjector(
              Modules.override(
                      new AppModule(
                          location, files, redactor, secrets, UiThread.swing(), devConfig))
                  .with(overrides));
      return compare(templateId, devConfig, injector, out, text, log);
    } catch (RuntimeException | Error e) {
      // Only the class: the message could hold anything.
      log.error("check template stopped class={}", e.getClass().getName());
      out.println(text.get("check.unexpected"));
      return COULD_NOT_RUN;
    }
  }

  /** Reads the configuration, then the template, compares them and prints the report. */
  private static int compare(
      String templateId,
      Optional<DevConfigFolder> devConfig,
      Injector injector,
      PrintStream out,
      UiText text,
      Logger log) {
    // The developer's folder, else this computer's copy of the library; nothing is downloaded. The
    // last file read is the one a failure is about.
    ConfigSource source =
        devConfig
            .<ConfigSource>map(folder -> folder)
            .orElseGet(() -> ConfigSource.library(injector.getInstance(LibrarySyncPort.class)));
    AtomicReference<String> lastRead = new AtomicReference<>("");
    ConfigurationSnapshot config;
    try {
      config =
          new Configuration(
                  path -> {
                    lastRead.set(path);
                    return source.read(path);
                  })
              .load();
    } catch (PortFailure failure) {
      String file = CheckReportPrinter.fileName(lastRead.get());
      return couldNotRun(
          log,
          out,
          "configuration code=" + failure.code(),
          text.get("check.configUnreadable", file));
    }

    TemplateReaderPort reader = injector.getInstance(TemplateReaderPort.class);
    TemplateInfo template;
    boolean viewersMayCopy;
    // Not checkAccess: it throws AccessDenied when this account may not copy the template, so the
    // check would stop with the not-shared line before it could report that viewers may not copy.
    try {
      template = reader.read(templateId);
      viewersMayCopy = reader.viewersMayCopy(templateId);
    } catch (PortFailure failure) {
      return couldNotRun(
          log,
          out,
          "template kind=" + failure.kind() + " code=" + failure.code(),
          text.get(readFailureLine(failure.kind())));
    }

    CheckReport report =
        new TemplateChecker(TextMeasurer.bundled()).check(config, template, viewersMayCopy);
    new CheckReportPrinter(text).print(report, out);
    // Counts and problem kinds only.
    log.info(
        "check template done outcome={} problems={} headsUps={} kinds={}",
        report.outcome(),
        report.problems().size(),
        report.notices().size(),
        report.problems().stream().map(Problem::kind).distinct().toList());
    return report.outcome() == CheckReport.Outcome.PASSED ? PASSED : PROBLEMS;
  }

  /** The message key of the line for a template that cannot be read. */
  private static String readFailureLine(PortFailure.Kind kind) {
    return switch (kind) {
      case AccessDenied, NotFound -> "check.read.notShared";
      case SignInExpired -> "check.read.signInAgain";
      case ConnectionLost -> "check.read.noConnection";
      default -> "check.read.failed";
    };
  }

  private static int couldNotRun(Logger log, PrintStream out, String reason, String line) {
    log.info("check template could not run reason={}", reason);
    out.println(line);
    return COULD_NOT_RUN;
  }
}
