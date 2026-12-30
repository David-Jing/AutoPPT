package autoppt.app.log;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.main.MainWindowViewModel;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.run.RunFactory;
import autoppt.app.ui.UiText;
import autoppt.app.work.CallingThreadBackgroundWork;
import autoppt.core.config.Configuration;
import autoppt.core.errors.ErrorModel;
import autoppt.core.fakes.FakeBibleSource;
import autoppt.core.fakes.FakeConnectivityProbe;
import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.FakeHymnStore;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.fakes.FakeSlidesCleaner;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.hymns.ShareHymn;
import autoppt.core.hymns.ShareKind;
import autoppt.core.layout.HymnLayout;
import autoppt.core.layout.PassageLayout;
import autoppt.core.layout.SimpleSlideLayout;
import autoppt.core.layout.TextBlockLayout;
import autoppt.core.layout.TextMeasurer;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.RowId;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import autoppt.core.model.VerseRange;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.run.MakeSlidesRun;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.service.ServiceStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.setup.SetupService;
import autoppt.core.testing.ConfigFiles;
import autoppt.core.testing.U2;
import autoppt.core.time.MonotonicClock;
import autoppt.core.time.RetryOnce;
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
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.bridge.SLF4JBridgeHandler;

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
  void theCheckTemplateFileNameNamesTheActiveAndTheRolledFiles() {
    // Added 2026-12-28, u6-template-check code-generation, Step 7 (security-design S5, NFR9.5).
    assertLogFileNames("check-template", "check-template");
  }

  @Test
  void withoutTheFileNamePropertyTheFilesAreNamedAutoppt() {
    // Added 2026-12-28, u6-template-check code-generation, Step 7.
    assertLogFileNames(null, "autoppt");
  }

  @Test
  void aFileNameThatIsNotAPlainNameIsIgnored() {
    // Added 2026-12-28, u6-template-check code-generation, Step 7: it can never name a path.
    assertLogFileNames("../x", "autoppt");
  }

  /** Configures a context as Logback does, with the property at {@code value}, or unset. */
  private void assertLogFileNames(String value, String base) {
    String folder = System.getProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY);
    String name = System.getProperty(AutoPptLogConfigurator.LOG_FILE_NAME_PROPERTY);
    Path logs = dir.resolve("logs");
    try {
      setProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY, logs.toString());
      setProperty(AutoPptLogConfigurator.LOG_FILE_NAME_PROPERTY, value);
      context = newContext();
      new AutoPptLogConfigurator().configure(context);

      RollingFileAppender<ILoggingEvent> file =
          (RollingFileAppender<ILoggingEvent>)
              context
                  .getLogger(Logger.ROOT_LOGGER_NAME)
                  .getAppender(AutoPptLogConfigurator.APPENDER);
      assertThat(Path.of(file.getFile())).isEqualTo(logs.resolve(base + ".log").toAbsolutePath());
      FixedWindowRollingPolicy rolling = (FixedWindowRollingPolicy) file.getRollingPolicy();
      assertThat(Path.of(rolling.getFileNamePattern()))
          .isEqualTo(logs.resolve(base + ".%i.log").toAbsolutePath());
    } finally {
      setProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY, folder);
      setProperty(AutoPptLogConfigurator.LOG_FILE_NAME_PROPERTY, name);
    }
  }

  private static void setProperty(String name, String value) {
    if (value == null) {
      System.clearProperty(name);
    } else {
      System.setProperty(name, value);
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

    String written = logFile();
    assertNoLeak(written);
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
    SLF4JBridgeHandler.removeHandlersForRootLogger();
    SLF4JBridgeHandler.install();
    String marker = UUID.randomUUID().toString();
    java.util.logging.Logger jul = java.util.logging.Logger.getLogger("com.example.jul");
    jul.warning("jul warning " + marker + " test-secret-jul");
    jul.info("jul info " + marker);

    String global = Files.readString(Path.of(folder).resolve(AutoPptLogConfigurator.FILE_NAME));
    assertThat(global).contains("jul warning " + marker + " [removed]");
    assertThat(global).doesNotContain("jul info " + marker, "test-secret-jul");
  }

  /** One slide type per editor kind, for the typed-text check below (U4 Step 18). */
  private static final String EVERY_EDITOR =
      """
      schemaVersion: 1
      types:
        - {key: bible-passage, name: "Bible Passage", tag: "autoppt:title-text 2", \
      layoutKind: passage, editor: passage, titleMaxLength: 40, titleSmallScale: 0.8}
        - {key: call-to-worship, name: "Call to Worship", tag: "autoppt:title-text 2", \
      layoutKind: reference-passage, editor: reference-passage, titleMaxLength: 40, \
      titleSmallScale: 0.8}
        - {key: hymn, name: "Hymn", tag: "autoppt:hymn-background", layoutKind: hymn, \
      editor: hymn, titleMaxLength: 40, titleSmallScale: 0.8}
        - {key: announcements, name: "Announcements", tag: "autoppt:title-text 2", \
      layoutKind: text-blocks, editor: text-blocks, titleMaxLength: 40, titleSmallScale: 0.8, \
      numberedItems: false}
        - {key: catechism, name: "Catechism", tag: "autoppt:title-text 4", \
      layoutKind: text-blocks, editor: catechism, titleMaxLength: 40, titleSmallScale: 0.8}
        - {key: spiritual-wisdom, name: "Spiritual Wisdom", tag: "autoppt:title-text 2", \
      layoutKind: quote, editor: quote, titleMaxLength: 40, titleSmallScale: 1.0}
        - {key: next-week-schedule, name: "Next Week's Schedule", tag: "autoppt:schedule", \
      layoutKind: schedule, editor: schedule}
        - {key: worship-header, name: "Worship Header", tag: "autoppt:title-text 1", \
      layoutKind: header, editor: header, titleMaxLength: 40, titleSmallScale: 0.8}
        - {key: sermon, name: "Sermon", tag: "autoppt:title-text 13", \
      passageTag: "autoppt:title-text 4", layoutKind: sermon, editor: sermon, titleMaxLength: 120, \
      titleSmallScale: 0.8}
        - {key: chinese-monthly-scripture, name: "Chinese Monthly Scripture", \
      tag: "autoppt:title-text 2", layoutKind: title-only, editor: title-only, \
      titleMaxLength: 40, titleSmallScale: 0.8}
        - {key: doxology, name: "Doxology", tag: "autoppt:static doxology", layoutKind: static}
      """;

  @Test
  void textTypedInEveryEditorIsNeverWrittenToTheLogBySavingOrMakingSlides() throws Exception {
    // Added 2026-12-25, u4-service-builder code-generation, Step 18 (S1, NFR9.2).
    String folder = System.getProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY);
    assumeTrue(folder != null, "the build sets the test log folder");
    RedactorHolder.set(redactor);
    LoggerFactory.getLogger("autoppt.test.global").info("global logging configured");
    Path logFile = Path.of(folder).resolve(AutoPptLogConfigurator.FILE_NAME);
    int before = Files.readString(logFile, StandardCharsets.UTF_8).length();

    String mark = UUID.randomUUID().toString().substring(0, 8);
    List<String> typed = new ArrayList<>();
    java.util.function.Function<String, String> text =
        part -> {
          String value = part + "-" + mark;
          typed.add(value);
          return value;
        };
    FakeLibrarySync library =
        ConfigFiles.libraryWithConfig(new FakeLibrarySync())
            .withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b2", 1, EVERY_EDITOR))
            .withFile(new LibraryFile(Configuration.LAYOUT, "d2", 1, EVERY_LAYOUT));
    Hymn hymn =
        new Hymn(
            "h1",
            "Love Incarnate",
            "en",
            List.of(),
            List.of(new HymnBlock(List.of("Love incarnate, Love divine"))),
            Optional.empty(),
            Optional.empty(),
            "sha");
    library.withHymn(hymn);
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT-typed"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    UserSettings settings = new UserSettings(location, files);
    CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
    // A slide for every type, so the run reaches FINISHED and writes every row (changed
    // 2026-12-25 after the code-generation review: the run used to end with nothing made).
    FakeGoogleSlides slides = new FakeGoogleSlides(everySlide());
    FakeBibleSource bible =
        new FakeBibleSource()
            .with(
                new Passage(
                    "John 8:12",
                    "John 8:12",
                    List.of(new VerseRange(43008012, 43008012)),
                    List.of(new Verse(8, 12, "I am the light"))));
    RunFactory runs =
        snapshot ->
            new MakeSlidesRun(
                slides,
                slides,
                slides,
                bible,
                new RetryOnce(duration -> {}),
                snapshot,
                new PassageLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                new HymnLayout(
                    TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts(), new Random(1)),
                new TextBlockLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                new SimpleSlideLayout(TextMeasurer.bundled(), snapshot.layout(), snapshot.fonts()),
                new FakeSlidesCleaner(),
                MonotonicClock.system());
    MainWindowViewModel model =
        new MainWindowViewModel(
            work,
            new ServiceStore(location, files),
            settings,
            library,
            new Configuration(library),
            bible,
            new ConnectionMonitor(
                new FakeConnectivityProbe(), work, duration -> {}, System::nanoTime),
            runs,
            new FakeGoogleAuth(),
            new ShareHymn(new FakeHymnStore(), library, MonotonicClock.system()),
            new ErrorModel("1.0.0", redactor),
            new UiText());
    model.open(new QuietWindow(), new Configuration(library).load(), Optional.empty());

    for (String key :
        List.of(
            "call-to-worship",
            "hymn",
            "announcements",
            "catechism",
            "spiritual-wisdom",
            "next-week-schedule",
            "worship-header",
            // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
            "sermon",
            "chinese-monthly-scripture",
            "doxology")) {
      model.add(key);
    }
    assertThat(model.state().rows()).hasSize(11);
    for (MainWindowViewModel.RowView view : model.state().rows()) {
      RowId id = view.id();
      model.setTitle(id, text.apply("Title"));
      // The passage reference as typed may be logged, quoted and cut (NFR9.2, FR15.4).
      model.setPassage(id, "John 8:12");
      model.passageFieldLeft(id);
      model.setItems(id, List.of(text.apply("Item"), text.apply("Item")));
      model.setText(id, text.apply("Body"));
      model.setSource(id, text.apply("Source"));
      model.setRoleName(id, "{Leader}", text.apply("Leader"));
      model.setSpeaker(id, text.apply("Speaker"));
      model.chooseHymn(id, hymn);
    }
    model.setDate(java.time.LocalDate.of(2026, 9, 27));
    model.makeSlides();

    String written = Files.readString(logFile, StandardCharsets.UTF_8).substring(before);
    // The whole run happened: the copy, every row written, finished, and the clean-up.
    assertThat(written).contains("run end outcome=FINISHED how=finished rows=11");
    assertThat(slides.writtenRows()).hasSize(11);
    assertThat(typed).isNotEmpty().allSatisfy(value -> assertThat(written).doesNotContain(value));
    assertThat(written).doesNotContain(mark);
  }

  @Test
  void savingAddingAndDeletingAHymnNeverLogsItsLyricsItsTitleOrTheName() throws Exception {
    // Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 14 (S1, NFR9.2). The hymn id
    // may be logged.
    String folder = System.getProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY);
    assumeTrue(folder != null, "the build sets the test log folder");
    RedactorHolder.set(redactor);
    LoggerFactory.getLogger("autoppt.test.global").info("global logging configured");
    Path logFile = Path.of(folder).resolve(AutoPptLogConfigurator.FILE_NAME);
    int before = Files.readString(logFile, StandardCharsets.UTF_8).length();

    Hymn shared =
        new Hymn(
            "morning-lantern",
            "Morning Lantern",
            "en",
            List.of(),
            List.of(new HymnBlock(List.of("Lanterns burn before the day"))),
            Optional.empty(),
            Optional.empty(),
            "sha");
    FakeLibrarySync library =
        ConfigFiles.libraryWithConfig(new FakeLibrarySync())
            .withFile(new LibraryFile(Configuration.SLIDE_TYPES, "b2", 1, EVERY_EDITOR))
            .withFile(new LibraryFile(Configuration.LAYOUT, "d2", 1, EVERY_LAYOUT))
            .withHymn(shared);
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT-shared"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    UserSettings settings = new UserSettings(location, files);
    settings.saveName("Priscilla Example");
    CallingThreadBackgroundWork work = new CallingThreadBackgroundWork();
    FakeHymnStore hymnStore = new FakeHymnStore().withHymn("morning-lantern", "sha");
    MainWindowViewModel model =
        new MainWindowViewModel(
            work,
            new ServiceStore(location, files),
            settings,
            library,
            new Configuration(library),
            new FakeBibleSource(),
            new ConnectionMonitor(
                new FakeConnectivityProbe(), work, duration -> {}, System::nanoTime),
            snapshot -> {
              throw new AssertionError("no slides are made here");
            },
            new FakeGoogleAuth(),
            new ShareHymn(hymnStore, library, MonotonicClock.system()),
            new ErrorModel("1.0.0", redactor),
            new UiText());
    model.open(new QuietWindow(), new Configuration(library).load(), Optional.empty());

    model.add("hymn");
    RowId saved = model.state().selected().orElseThrow();
    model.chooseHymn(saved, shared);
    model.editHymnLyrics(saved, "Lanterns burn at dawn");
    model.shareHymn(saved, ShareKind.SAVE);
    model.add("hymn");
    RowId added = model.state().selected().orElseThrow();
    model.addNewHymn(added, "Quiet Harbour", "Ships come home at night");
    model.shareHymn(added, ShareKind.ADD);
    model.shareHymn(saved, ShareKind.DELETE);

    String written = Files.readString(logFile, StandardCharsets.UTF_8).substring(before);
    assertThat(written)
        .contains(
            "action=save hymn=morning-lantern result=saved",
            "action=add hymn=quiet-harbour result=saved",
            "action=delete hymn=morning-lantern result=deleted")
        .doesNotContain(
            "Lanterns burn", "Ships come home", "Morning Lantern", "Quiet Harbour", "Priscilla");
  }

  /** Every layout value the eleven kinds above read, as in the shared library's layout.yaml. */
  private static final String EVERY_LAYOUT =
      """
      schemaVersion: 1
      verseGap: 12
      safetyMargin: 0
      sourceIndent: 6
      referenceRightIndent: 36
      emptyRoleText: "N/A"
      sideInset: 7.2
      verseTextStart: 0
      verseNumberScale: 0.65
      verseNumberGap: 2
      wideVerseNumberGap: 1
      blockGap: 12
      paragraphGap: 12
      hymnSplitFrom: 0.4
      hymnSplitTo: 0.8
      """;

  private static Placeholder box(String name) {
    return new Placeholder(
        name, Optional.of(new BoxSize(800, 400, 28)), Optional.of("Century Gothic"));
  }

  private static TemplateSlide titled(String id, String tag) {
    return new TemplateSlide(id, List.of(tag), List.of(box("{Title}"), box("{Text}")), Set.of());
  }

  /** A slide for each tag of {@link #EVERY_EDITOR}, one hymn background and the one role. */
  private static TemplateInfo everySlide() {
    return new TemplateInfo(
        "t1",
        List.of(
            titled("s2", "autoppt:title-text 2"),
            titled("bg0", "autoppt:hymn-background"),
            titled("s4", "autoppt:title-text 4"),
            new TemplateSlide("sch", List.of("autoppt:schedule"), List.of(), Set.of()),
            titled("s1", "autoppt:title-text 1"),
            titled("s13", "autoppt:title-text 13"),
            new TemplateSlide("dox", List.of("autoppt:static doxology"), List.of(), Set.of())),
        List.of(new ScheduleRole("Leader", "{Leader}")),
        List.of(new HymnBackground(0, "bg0")));
  }

  /** The main window's side, with nothing shown. */
  private static final class QuietWindow implements MainWindowViewModel.Listener {
    @Override
    public void changed(MainWindowViewModel.State state) {}

    @Override
    public void showError(ErrorModel.Problem problem, String supportText) {}

    @Override
    public void openProgress(ProgressViewModel progress) {}

    @Override
    public void openLink(URI link) {}

    @Override
    public void openSignInAgain() {}

    @Override
    public void place(UserSettings.Theme theme, Optional<UserSettings.WindowBounds> bounds) {}

    @Override
    public void showServiceRecovered(String line) {}

    @Override
    public void showHymnProblem(MainWindowViewModel.HymnProblem problem) {}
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
