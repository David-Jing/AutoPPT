package autoppt.app.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.setup.SetupService;
import autoppt.core.testing.U2;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.jul.LevelChangePropagator;
import ch.qos.logback.classic.spi.Configurator.ExecutionStatus;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.util.LogbackMDCAdapter;
import ch.qos.logback.core.Appender;
import ch.qos.logback.core.ConsoleAppender;
import ch.qos.logback.core.rolling.FixedWindowRollingPolicy;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeBasedTriggeringPolicy;
import ch.qos.logback.core.status.NopStatusListener;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@U2
class LoggingTest {

  @TempDir Path dir;

  private final Redactor redactor = new Redactor();
  private LoggerContext context;

  @AfterEach
  void reset() {
    if (context != null) {
      context.stop();
    }
    RedactorHolder.clearForTests();
  }

  private Logger logger(Level appLevel) {
    RedactorHolder.set(redactor);
    context = newContext();
    AutoPptLogConfigurator.install(context, dir.resolve("logs"), appLevel);
    return context.getLogger("autoppt.test");
  }

  /** A context of its own, as SLF4J's provider builds the app's one, so tests do not share it. */
  private static LoggerContext newContext() {
    LoggerContext fresh = new LoggerContext();
    fresh.setMDCAdapter(new LogbackMDCAdapter());
    return fresh;
  }

  private String logFile() throws IOException {
    context.stop();
    return Files.readString(dir.resolve("logs").resolve("autoppt.log"), StandardCharsets.UTF_8);
  }

  @Test
  void theConfiguratorInstallsOneRollingFileAndStopsLogbacksOtherConfigurators() {
    String before = System.getProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY);
    System.setProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY, dir.toString());
    try {
      context = newContext();
      ExecutionStatus status = new AutoPptLogConfigurator().configure(context);

      assertThat(status).isEqualTo(ExecutionStatus.DO_NOT_INVOKE_NEXT_IF_ANY);
      List<Appender<ILoggingEvent>> appenders = new ArrayList<>();
      Iterator<Appender<ILoggingEvent>> each =
          context.getLogger(Logger.ROOT_LOGGER_NAME).iteratorForAppenders();
      each.forEachRemaining(appenders::add);
      assertThat(appenders).hasSize(1).noneMatch(ConsoleAppender.class::isInstance);
      RollingFileAppender<ILoggingEvent> file =
          (RollingFileAppender<ILoggingEvent>) appenders.get(0);
      assertThat(Path.of(file.getFile())).isEqualTo(dir.resolve("autoppt.log").toAbsolutePath());
      FixedWindowRollingPolicy rolling = (FixedWindowRollingPolicy) file.getRollingPolicy();
      assertThat(rolling.getMinIndex()).isEqualTo(1);
      assertThat(rolling.getMaxIndex()).isEqualTo(4);
      assertThat(
              ((SizeBasedTriggeringPolicy<ILoggingEvent>) file.getTriggeringPolicy())
                  .getMaxFileSize()
                  .getSize())
          .isEqualTo(1024L * 1024);
      assertThat(context.getStatusManager().getCopyOfStatusListenerList())
          .anyMatch(NopStatusListener.class::isInstance);
      assertThat(context.getCopyOfListenerList()).anyMatch(LevelChangePropagator.class::isInstance);
      assertThat(context.getLogger(Logger.ROOT_LOGGER_NAME).getLevel()).isEqualTo(Level.WARN);
    } finally {
      if (before == null) {
        System.clearProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY);
      } else {
        System.setProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY, before);
      }
    }
  }

  @Test
  void aTokenKeptOnlyInSecretsJsonIsRemovedFromAMessageOfNoFixedShape() throws Exception {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    Files.writeString(
        location.secretsFile(),
        "{\"schemaVersion\":1,\"googleClientId\":\"cid-1\",\"googleClientSecret\":\"cs-77aa\","
            + "\"esvKey\":\"esv-88bb\",\"libraryToken\":\"lib-tok-9f3a\","
            + "\"libraryRepository\":\"owner/AutoPPTData\"}");
    Logger log = logger(Level.INFO);

    assertThat(new FileSecretStore(location, files, redactor).load()).isPresent();
    log.warn("refresh reply was <<lib-tok-9f3a>> and then{}", "xx-esv-88bb-yy");

    String written = logFile();
    assertThat(written).contains("refresh reply was <<[removed]>>", "xx-[removed]-yy");
    assertThat(written).doesNotContain("lib-tok-9f3a", "esv-88bb");
  }

  @Test
  void theFailingCasesOfNfr96cLeaveNoBodyEmailOrSecretAtInfo() throws Exception {
    Logger log = logger(Level.INFO);

    logFailingCases(log);

    String written = logFile();
    assertNoLeak(written);
    assertThat(written)
        .contains("code=ESV_500 kind=ServerBusy", "code=DRIVE_403 kind=AccessDenied");
  }

  @Test
  void theFailingCasesOfNfr96cLeaveNoBodyEmailOrSecretAtDebug() throws Exception {
    Logger log = logger(Level.DEBUG);

    logFailingCases(log);
    log.debug("debug detail Authorization: Bearer ya29.debug-token-1 client cs-123456");

    String written = logFile();
    assertNoLeak(written);
    assertThat(written).contains("debug detail Authorization: [removed]");
    assertThat(written).doesNotContain("ya29.debug-token-1");
  }

  private void logFailingCases(Logger log) throws IOException {
    redactor.register("cs-123456");
    log.warn(
        "esv call failed",
        new PortFailure(
            Kind.ServerBusy,
            "ESV_500",
            new IOException("500 body: In the beginning God created the heavens")));
    log.warn(
        "drive call failed",
        new PortFailure(
            Kind.AccessDenied, "DRIVE_403", new IOException("403 grace@example.com cannot copy")));
    Path setupFile = dir.resolve("bad-setup.yaml");
    Files.writeString(
        setupFile, "schemaVersion: 1\nesvKey: esv-secret-77\n  libraryToken: [lib-secret-88\n");
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT-setup"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    SetupService setup =
        new SetupService(
            new FakeBibleSource(),
            new FakeLibrarySync(),
            new FileSecretStore(location, files, redactor),
            redactor);
    try {
      setup.acceptSetupFile(setupFile);
    } catch (PortFailure failure) {
      log.warn("setup file refused code={}", failure.code(), failure);
    }
    log.info(
        "sign-in failed",
        new PortFailure(
            Kind.KeyRejected,
            "GOOGLE_TOKEN_EXCHANGE_INVALID_CLIENT",
            new IOException("{\"error\":\"invalid_client\",\"client_secret\":\"cs-123456\"}")));
  }

  private static void assertNoLeak(String written) {
    assertThat(written)
        .doesNotContain(
            "In the beginning",
            "grace@example.com",
            "esv-secret-77",
            "lib-secret-88",
            "cs-123456",
            "invalid_client\"");
    assertThat(written).contains("java.io.IOException", "autoppt.core.ports.PortFailure");
  }

  @Test
  void anExceptionOnTheSwingThreadIsLoggedSafelyAndNothingReachesTheConsole() throws Exception {
    logger(Level.INFO);
    String written =
        withCapturedConsole(
            context.getLogger("autoppt.app.uncaught"),
            () -> {
              SwingUtilities.invokeLater(
                  () -> {
                    throw new IllegalStateException("swing says test-secret-555");
                  });
              SwingUtilities.invokeAndWait(() -> {});
              SwingUtilities.invokeAndWait(() -> {});
            });

    assertThat(written).isEmpty();
    String file = logFile();
    assertThat(file).contains("uncaught thread=AWT-EventQueue", "java.lang.IllegalStateException");
    assertThat(file).doesNotContain("swing says", "test-secret-555");
  }

  @Test
  void anExceptionOnAVirtualThreadIsLoggedSafelyAndNothingReachesTheConsole() throws Exception {
    logger(Level.INFO);
    String marker = "virtual-" + UUID.randomUUID();
    String written =
        withCapturedConsole(
            context.getLogger("autoppt.app.uncaught"),
            () ->
                Thread.ofVirtual()
                    .name(marker)
                    .start(
                        () -> {
                          throw new IllegalArgumentException("virtual says test-secret-666");
                        })
                    .join());

    assertThat(written).isEmpty();
    String file = logFile();
    assertThat(file).contains("uncaught thread=" + marker, "java.lang.IllegalArgumentException");
    assertThat(file).doesNotContain("virtual says", "test-secret-666");
  }

  @Test
  void anExceptionWhoseMessageHoldsASecretIsLoggedWithoutTheMessageOrTheSecret() throws Exception {
    Logger log = logger(Level.INFO);
    redactor.register("refresh-1//secret-xyz");
    IllegalStateException failure =
        new IllegalStateException(
            "token refresh-1//secret-xyz rejected", new IOException("reply body with a passage"));
    failure.addSuppressed(new RuntimeException("suppressed holds refresh-1//secret-xyz"));

    log.error("call failed", failure);

    String written = logFile();
    assertThat(written)
        .contains(
            "call failed",
            "code=UNEXPECTED kind=Unexpected",
            "java.lang.IllegalStateException",
            "Suppressed: java.lang.RuntimeException",
            "Caused by: java.io.IOException");
    assertThat(written)
        .doesNotContain("refresh-1//secret-xyz", "rejected", "reply body", "suppressed holds");
  }

  @Test
  void theAppsLoggersFollowTheLevelSettingOthersStayAtWarnAndJulIsBridgedAndRedacted()
      throws Exception {
    assertThat(AutoPptLogConfigurator.appLevel("DEBUG", null)).isEqualTo(Level.DEBUG);
    assertThat(AutoPptLogConfigurator.appLevel(null, " debug ")).isEqualTo(Level.DEBUG);
    assertThat(AutoPptLogConfigurator.appLevel("info", "DEBUG")).isEqualTo(Level.INFO);
    assertThat(AutoPptLogConfigurator.appLevel(null, null)).isEqualTo(Level.INFO);

    Logger app = logger(Level.INFO);
    Logger other = context.getLogger("com.example.library");
    app.debug("app debug hidden");
    app.info("app info shown");
    other.info("other info hidden");
    other.warn("other warn shown");
    String written = logFile();
    assertThat(written).contains("app info shown", "other warn shown");
    assertThat(written).doesNotContain("app debug hidden", "other info hidden");

    String folder = System.getProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY);
    assumeTrue(folder != null, "the build sets the test log folder");
    RedactorHolder.set(redactor);
    redactor.register("test-secret-jul");
    LoggerFactory.getLogger("autoppt.test.global").info("global logging configured");
    JulBridge.install();
    String marker = UUID.randomUUID().toString();
    java.util.logging.Logger jul = java.util.logging.Logger.getLogger("com.example.jul");
    jul.warning("jul warning " + marker + " test-secret-jul");
    jul.info("jul info " + marker);

    String global = Files.readString(Path.of(folder).resolve(AutoPptLogConfigurator.FILE_NAME));
    assertThat(global).contains("jul warning " + marker + " [removed]");
    assertThat(global).doesNotContain("jul info " + marker, "test-secret-jul");
  }

  /** Runs the action with the console captured and the safe handler as the default one. */
  private static String withCapturedConsole(Logger uncaught, ThrowingAction action)
      throws Exception {
    PrintStream out = System.out;
    PrintStream err = System.err;
    Thread.UncaughtExceptionHandler handler = Thread.getDefaultUncaughtExceptionHandler();
    ByteArrayOutputStream console = new ByteArrayOutputStream();
    PrintStream capture = new PrintStream(console, true, StandardCharsets.UTF_8);
    System.setOut(capture);
    System.setErr(capture);
    Thread.setDefaultUncaughtExceptionHandler(new SafeUncaughtExceptionHandler(uncaught));
    try {
      action.run();
    } finally {
      Thread.setDefaultUncaughtExceptionHandler(handler);
      System.setOut(out);
      System.setErr(err);
    }
    return console.toString(StandardCharsets.UTF_8);
  }

  @FunctionalInterface
  private interface ThrowingAction {
    void run() throws Exception;
  }
}
