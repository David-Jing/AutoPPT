package autoppt.app.check;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import autoppt.app.log.AutoPptLogConfigurator;
import autoppt.core.config.Configuration;
import autoppt.core.config.DevConfigFolder;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.model.BoxSize;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.LibraryFile;
import autoppt.core.model.Placeholder;
import autoppt.core.model.ScheduleRole;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.testing.ConfigFiles;
import com.google.inject.AbstractModule;
import com.google.inject.Module;
import com.google.inject.util.Modules;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.LoggerFactory;
import org.slf4j.bridge.SLF4JBridgeHandler;

/**
 * The program of Check template (u6-template-check plan Step 8; security-design S1, S1a, S2, S6,
 * D1; BR5.1 to BR5.5), with a fake template reader and no real Google call.
 */
class CheckTemplateMainTest {

  private static final String PASSAGE_TAG = "autoppt:title-text 2";
  private static final String HYMN_TAG = "autoppt:hymn-background";

  /** Made-up values, as secrets.json holds them. */
  private static final List<String> SECRETS =
      List.of(
          "test-client-id-111",
          "test-client-secret-222",
          "test-esv-key-333",
          "test-library-token-444",
          "test-owner/test-library-555",
          "test-refresh-token-666");

  /** Text from a slide's table, which the reader reads and the report must never show. */
  private static final String SLIDE_TEXT = "Elder Grace Slide Text";

  private static final String UNEXPECTED =
      "Check template stopped on an unexpected problem. See the log.";

  @TempDir Path dir;

  private AppDataLocation location;
  private Thread.UncaughtExceptionHandler handlerBefore;

  /** What one run printed and returned. */
  private record Run(int exitCode, List<String> lines, String standardError) {}

  @BeforeEach
  void setUp() {
    location = AppDataLocation.at(dir.resolve("AutoPPT"));
    handlerBefore = Thread.getDefaultUncaughtExceptionHandler();
  }

  @AfterEach
  void putBack() {
    Thread.setDefaultUncaughtExceptionHandler(handlerBefore);
    if (SLF4JBridgeHandler.isInstalled()) {
      SLF4JBridgeHandler.uninstall();
    }
    RedactorHolder.clearForTests();
  }

  @Test
  void withNoTemplateIdItSaysHowToGiveOneBeforeAnythingIsRead() {
    FakeGoogleSlides google = new FakeGoogleSlides(matching());
    Properties blank = properties("  ", dir.resolve("missing"));
    Properties none = new Properties();

    for (Properties properties : List.of(none, blank)) {
      Run run = run(properties, reader(google));

      assertThat(run.lines())
          .containsExactly(
              "Give the template's id: ./gradlew :app:checkTemplate -PtemplateId=<id>");
      assertThat(run.exitCode()).isEqualTo(2);
    }
    assertThat(google.calls()).isEmpty();
  }

  @Test
  void withNoSavedSignInItStopsBeforeTheConfigurationIsRead() throws IOException {
    FakeGoogleSlides google = new FakeGoogleSlides(matching());
    // A folder that is not there: had the configuration been read first, its line would show.
    Properties properties = properties("t1", dir.resolve("missing"));

    Run noSecrets = run(properties, reader(google));
    savedKeys();
    Run noRefreshToken = run(properties, reader(google));

    for (Run run : List.of(noSecrets, noRefreshToken)) {
      assertThat(run.lines()).containsExactly("Open AutoPPT and sign in first.");
      assertThat(run.exitCode()).isEqualTo(2);
    }
    assertThat(google.calls()).isEmpty();
  }

  @Test
  void aConfigurationThatCannotBeReadEndsTheRunWithOneLineNamingTheFile() throws IOException {
    signedIn();
    FakeGoogleSlides google = new FakeGoogleSlides(matching());

    // No library on this computer, then one with no fonts.yaml, then a developer's bad file.
    Run noLibrary = run(properties("t1", null), reader(google));
    FakeLibrarySync library = new FakeLibrarySync();
    for (Map.Entry<String, String> file : configuration().entrySet()) {
      if (!file.getKey().equals(Configuration.FONTS)) {
        library.withFile(new LibraryFile(file.getKey(), "sha", 1, file.getValue()));
      }
    }
    Run noFonts = run(properties("t1", null), readerAndLibrary(google, library));
    Path folder = developerFolder();
    Files.writeString(folder.resolve("slide-types.yaml"), "schemaVersion: 1\ntypes: [\n");
    Run badFile = run(properties("t1", folder), reader(google));

    assertThat(noLibrary.lines())
        .containsExactly("Check template can't read app.yaml (CONFIG_MISSING).");
    assertThat(noFonts.lines())
        .containsExactly("Check template can't read fonts.yaml (CONFIG_MISSING).");
    assertThat(badFile.lines())
        .singleElement()
        .asString()
        .startsWith("slide-types.yaml in the developer configuration folder ")
        .contains("is not valid");
    assertThat(List.of(noLibrary.exitCode(), noFonts.exitCode(), badFile.exitCode()))
        .containsOnly(2);
    assertThat(google.calls()).isEmpty();
  }

  @Test
  void aTemplateThatCannotBeReadPrintsTheLineForTheKindOfFailure() throws IOException {
    signedIn();
    Properties properties = properties("t1", developerFolder());
    String notShared =
        "This template can't be opened with your Google account. Check the id, and that it's"
            + " shared with you.";
    Map<Kind, String> lines =
        Map.of(
            Kind.AccessDenied, notShared,
            Kind.NotFound, notShared,
            Kind.SignInExpired, "Sign in again in AutoPPT, then run the check again.",
            Kind.ConnectionLost, "No internet connection.",
            Kind.TimedOut, "Couldn't read the template. Try again.",
            Kind.ServerBusy, "Couldn't read the template. Try again.");

    lines.forEach(
        (kind, line) -> {
          FakeGoogleSlides google = new FakeGoogleSlides(matching());
          google.readFailures().failNext(kind);

          Run run = run(properties, reader(google));

          assertThat(run.lines()).as(kind.name()).containsExactly(line);
          assertThat(run.exitCode()).isEqualTo(2);
        });
    // The copy setting is the second read; its failure compares nothing either.
    FakeGoogleSlides google = new FakeGoogleSlides(matching());
    google.viewersMayCopyFailures().failNext(Kind.AccessDenied);
    Run run = run(properties, reader(google));
    assertThat(run.lines()).containsExactly(notShared);
    assertThat(run.exitCode()).isEqualTo(2);
  }

  @Test
  void aTemplateThatMatchesPassesWithExitCodeZeroAndIsOnlyReadAndAskedAboutCopying()
      throws IOException {
    signedIn();
    FakeGoogleSlides google = new FakeGoogleSlides(matching());

    Run run = run(properties("t1", developerFolder()), reader(google));

    assertThat(run.lines()).containsExactly("Check template passed.");
    assertThat(run.exitCode()).isZero();
    // Never checkAccess (S6).
    assertThat(google.calls()).containsExactly("read", "viewersMayCopy");
  }

  @Test
  void aTemplateWithProblemsPrintsThemThenTheHeadsUpsAndExitsWithOne() throws IOException {
    signedIn();
    FakeGoogleSlides google = new FakeGoogleSlides(failing());
    google.setViewersMayCopy(false);

    Run run = run(properties("t1", developerFolder()), reader(google));

    assertThat(run.lines())
        .containsExactly(
            "Slide 1 (\"autoppt:title-text 2\") has no {Text}.",
            "People the template is shared with can't copy it. In Drive's Share settings, let"
                + " viewers download, print and copy.",
            "Heads-up (these do not fail the check):",
            "Slide 3 has the tag \"autoppt:title-text 3\", which no slide type uses.",
            "Check template found 2 problems.");
    assertThat(run.exitCode()).isEqualTo(1);
  }

  @Test
  void noSecretAndNoSlideTextReachesTheReportTheLogOrStandardError() throws IOException {
    signedIn();
    Properties properties = properties("t1", developerFolder());
    String marker = startOfTheLog();
    String reply = "500 " + String.join(" ", SECRETS) + " " + SLIDE_TEXT;
    FakeGoogleSlides unreadable = new FakeGoogleSlides(failing());
    unreadable
        .readFailures()
        .failNext(new PortFailure(Kind.ServerBusy, "SLIDES_500", new IOException(reply)));
    FakeGoogleSlides readable = new FakeGoogleSlides(failing());
    // A line a Google library would log through java.util.logging, holding a secret.
    String julLine = "jul warning " + marker + " " + SECRETS.get(1);

    Run couldNotRun = run(properties, reader(logging(julLine, unreadable)));
    Run problems = run(properties, reader(logging(julLine, readable)));

    assertThat(couldNotRun.exitCode()).isEqualTo(2);
    assertThat(problems.exitCode()).isEqualTo(1);
    String log = logSince(marker);
    assertThat(log)
        .contains(
            "jul warning " + marker + " [removed]",
            "check template could not run reason=template kind=ServerBusy code=SLIDES_500",
            "check template done outcome=FAILED problems=1");
    for (String output :
        List.of(
            String.join("\n", couldNotRun.lines()),
            String.join("\n", problems.lines()),
            couldNotRun.standardError(),
            problems.standardError(),
            log)) {
      assertThat(output).doesNotContain(SECRETS).doesNotContain(SLIDE_TEXT);
    }
  }

  @Test
  void anUnexpectedProblemPrintsOneLineAndLogsOnlyTheExceptionsClass() throws IOException {
    signedIn();
    Properties properties = properties("t1", developerFolder());
    String marker = startOfTheLog();
    TemplateReaderPort broken =
        new ForwardingReader(new FakeGoogleSlides(matching())) {
          @Override
          public TemplateInfo read(String templateId) {
            throw new IllegalStateException("boom " + SLIDE_TEXT);
          }
        };

    Run run = run(properties, reader(broken));

    assertThat(run.lines()).containsExactly(UNEXPECTED);
    assertThat(run.exitCode()).isEqualTo(2);
    assertThat(logSince(marker))
        .contains("check template stopped class=java.lang.IllegalStateException")
        .doesNotContain("boom", SLIDE_TEXT);
  }

  // The run and its inputs.

  private Run run(Properties properties, Module overrides) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    ByteArrayOutputStream err = new ByteArrayOutputStream();
    PrintStream errBefore = System.err;
    System.setErr(new PrintStream(err, true, StandardCharsets.UTF_8));
    int exitCode;
    try {
      exitCode =
          CheckTemplateMain.run(
              location, properties, new PrintStream(out, true, StandardCharsets.UTF_8), overrides);
    } finally {
      System.setErr(errBefore);
    }
    return new Run(
        exitCode,
        out.toString(StandardCharsets.UTF_8).lines().toList(),
        err.toString(StandardCharsets.UTF_8));
  }

  private static Properties properties(String templateId, Path configFolder) {
    Properties properties = new Properties();
    properties.setProperty(CheckTemplateMain.TEMPLATE_ID_PROPERTY, templateId);
    if (configFolder != null) {
      properties.setProperty(DevConfigFolder.PROPERTY, configFolder.toString());
    }
    return properties;
  }

  private static Module reader(TemplateReaderPort reader) {
    return new AbstractModule() {
      @Override
      protected void configure() {
        bind(TemplateReaderPort.class).toInstance(reader);
      }
    };
  }

  private static Module readerAndLibrary(TemplateReaderPort reader, LibrarySyncPort library) {
    return Modules.combine(
        reader(reader),
        new AbstractModule() {
          @Override
          protected void configure() {
            bind(LibrarySyncPort.class).toInstance(library);
          }
        });
  }

  /** A reader that logs the line through java.util.logging before each template read. */
  private static TemplateReaderPort logging(String line, TemplateReaderPort reader) {
    return new ForwardingReader(reader) {
      @Override
      public TemplateInfo read(String templateId) throws PortFailure {
        java.util.logging.Logger.getLogger("com.example.googleclient").warning(line);
        return super.read(templateId);
      }
    };
  }

  private static class ForwardingReader implements TemplateReaderPort {
    private final TemplateReaderPort reader;

    ForwardingReader(TemplateReaderPort reader) {
      this.reader = reader;
    }

    @Override
    public void checkAccess(String templateId) throws PortFailure {
      reader.checkAccess(templateId);
    }

    @Override
    public TemplateInfo read(String templateId) throws PortFailure {
      return reader.read(templateId);
    }

    @Override
    public boolean viewersMayCopy(String templateId) throws PortFailure {
      return reader.viewersMayCopy(templateId);
    }
  }

  private FileSecretStore savedKeys() throws IOException {
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    FileSecretStore store = new FileSecretStore(location, files, new Redactor());
    store.saveKeys(
        new SetupKeys(
            SECRETS.get(0), SECRETS.get(1), SECRETS.get(2), SECRETS.get(3), SECRETS.get(4)));
    return store;
  }

  private void signedIn() throws IOException {
    savedKeys().saveRefreshToken(SECRETS.get(5));
  }

  private static Map<String, String> configuration() {
    return Map.of(
        Configuration.APP, ConfigFiles.APP,
        Configuration.SLIDE_TYPES, ConfigFiles.TYPES,
        Configuration.NORMAL_PRESET, ConfigFiles.NORMAL,
        Configuration.LAYOUT, ConfigFiles.LAYOUT,
        Configuration.FONTS, ConfigFiles.FONTS);
  }

  /** A developer's configuration folder, laid out like the library's config/ folder. */
  private Path developerFolder() throws IOException {
    Path folder = dir.resolve("config");
    Files.createDirectories(folder.resolve("presets"));
    for (Map.Entry<String, String> file : configuration().entrySet()) {
      Files.writeString(
          folder.resolve(file.getKey().substring("config/".length())), file.getValue());
    }
    return folder;
  }

  /** A template that matches the test configuration: one passage slide and a hymn background. */
  private static TemplateInfo matching() {
    return template(List.of(slide("s1", PASSAGE_TAG, "{Title}", "{Text}"), hymn()));
  }

  /** A passage slide with no {Text}, and a slide with a tag no type uses. */
  private static TemplateInfo failing() {
    return template(
        List.of(
            slide("s1", PASSAGE_TAG, "{Title}"),
            hymn(),
            slide("s3", "autoppt:title-text 3", "{Title}")));
  }

  private static TemplateInfo template(List<TemplateSlide> slides) {
    return new TemplateInfo(
        "t1",
        slides,
        List.of(new ScheduleRole(SLIDE_TEXT, "{Elder}")),
        List.of(new HymnBackground(0, "s2")));
  }

  private static TemplateSlide hymn() {
    return slide("s2", HYMN_TAG, "{Title}", "{Text}");
  }

  private static TemplateSlide slide(String id, String tag, String... placeholders) {
    return new TemplateSlide(
        id,
        List.of(tag),
        List.of(placeholders).stream()
            .map(
                name ->
                    new Placeholder(
                        name,
                        Optional.of(new BoxSize(640, 360, 36)),
                        Optional.of("Century Gothic")))
            .toList(),
        Set.of("Century Gothic"));
  }

  // The log file of the test run.

  private static Path logFile() {
    String folder = System.getProperty(AutoPptLogConfigurator.LOG_FOLDER_PROPERTY);
    assumeTrue(folder != null, "the build sets the test log folder");
    return Path.of(folder).resolve(AutoPptLogConfigurator.FILE_NAME);
  }

  /** Writes a marker line, after which this test's lines follow. */
  private static String startOfTheLog() {
    logFile();
    RedactorHolder.set(new Redactor());
    String marker = UUID.randomUUID().toString();
    LoggerFactory.getLogger("autoppt.test.global").info("check test starts {}", marker);
    return marker;
  }

  private static String logSince(String marker) throws IOException {
    String log = Files.readString(logFile(), StandardCharsets.UTF_8);
    return log.substring(log.indexOf("check test starts " + marker));
  }
}
