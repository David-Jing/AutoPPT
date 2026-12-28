package autoppt.app.check;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.SingleInstanceGuard;
import autoppt.core.config.Configuration;
import autoppt.core.fakes.FakeGoogleSlides;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.log.RedactorHolder;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Placeholder;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.ports.TemplateReaderPort;
import autoppt.core.secrets.FileSecretStore;
import autoppt.core.secrets.SetupKeys;
import autoppt.core.testing.ConfigFiles;
import com.google.inject.AbstractModule;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.bridge.SLF4JBridgeHandler;

/**
 * Check template leaves the app's files alone (u6-template-check plan Step 8; security-design S4,
 * NFR9.4): a whole app-data folder, the real file stores, the configuration from the library cache,
 * and the single-copy lock held as an open AutoPPT holds it (S7).
 */
class CheckTemplateFilesTest {

  @TempDir Path dir;

  private final Thread.UncaughtExceptionHandler handlerBefore =
      Thread.getDefaultUncaughtExceptionHandler();

  @AfterEach
  void putBack() {
    Thread.setDefaultUncaughtExceptionHandler(handlerBefore);
    if (SLF4JBridgeHandler.isInstalled()) {
      SLF4JBridgeHandler.uninstall();
    }
    RedactorHolder.clearForTests();
  }

  @Test
  void aCheckBesideTheOpenAppLeavesEveryFileOfItsFolderAsItWas() throws Exception {
    AppDataLocation location = AppDataLocation.at(dir.resolve("AutoPPT"));
    appDataFolder(location);
    Map<String, String> before = contents(location.root());
    FakeGoogleSlides google = new FakeGoogleSlides(template());
    Properties properties = new Properties();
    properties.setProperty(CheckTemplateMain.TEMPLATE_ID_PROPERTY, "t1");
    ByteArrayOutputStream out = new ByteArrayOutputStream();

    int exitCode;
    SingleInstanceGuard guard = new SingleInstanceGuard(PlatformPermissions.forThisSystem());
    try (SingleInstanceGuard.Held openApp = guard.tryAcquire(location.lockFile()).orElseThrow()) {
      exitCode =
          CheckTemplateMain.run(
              location,
              properties,
              new PrintStream(out, true, StandardCharsets.UTF_8),
              new AbstractModule() {
                @Override
                protected void configure() {
                  bind(TemplateReaderPort.class).toInstance(google);
                }
              });
      assertThat(openApp.isValid()).isTrue();
    }

    assertThat(out.toString(StandardCharsets.UTF_8).lines())
        .containsExactly("Check template passed.");
    assertThat(exitCode).isZero();
    assertThat(contents(location.root())).isEqualTo(before);
  }

  private static void appDataFolder(AppDataLocation location) throws IOException {
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    FileSecretStore secrets = new FileSecretStore(location, files, new Redactor());
    secrets.saveKeys(
        new SetupKeys(
            "test-client-id",
            "test-client-secret",
            "test-esv-key",
            "test-library-token",
            "test-owner/test-library"));
    secrets.saveRefreshToken("test-refresh-token");
    Files.writeString(location.settingsFile(), "{\"name\": \"Test Operator\"}");
    Files.writeString(location.serviceFile(), "{\"rows\": []}");
    Files.writeString(location.root().resolve(PrivateFiles.TEMP_PREFIX + "0011223344"), "half");
    Files.createFile(location.lockFile());
    libraryCache(location.libraryFolder());
  }

  /** The five configuration files as last synced, with the cache's marker. */
  private static void libraryCache(Path library) throws IOException {
    Map<String, String> configuration =
        Map.of(
            Configuration.APP, ConfigFiles.APP,
            Configuration.SLIDE_TYPES, ConfigFiles.TYPES,
            Configuration.NORMAL_PRESET, ConfigFiles.NORMAL,
            Configuration.LAYOUT, ConfigFiles.LAYOUT,
            Configuration.FONTS, ConfigFiles.FONTS);
    Files.createDirectories(library.resolve("config/presets"));
    for (Map.Entry<String, String> file : configuration.entrySet()) {
      Files.writeString(library.resolve(file.getKey()), file.getValue());
    }
    String index =
        configuration.entrySet().stream()
            .map(file -> "\"" + file.getKey() + "\": \"" + blobSha(file.getValue()) + "\"")
            .collect(Collectors.joining(", "));
    Files.writeString(
        library.resolve("complete.json"),
        "{\"schemaVersion\": 1, \"commitSha\": \""
            + "a".repeat(40)
            + "\", \"treeSha\": \""
            + "b".repeat(40)
            + "\", \"writtenAt\": \"2026-12-28T00:00:00Z\", \"files\": {"
            + index
            + "}}");
  }

  /** The library's SHA of a file: SHA-1 of "blob <length>", a zero byte and the bytes. */
  private static String blobSha(String content) {
    byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-1");
      digest.update(("blob " + bytes.length + "\0").getBytes(StandardCharsets.US_ASCII));
      return HexFormat.of().formatHex(digest.digest(bytes));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Every folder, and every file with its bytes, by path inside the folder. */
  private static Map<String, String> contents(Path root) throws IOException {
    Map<String, String> contents = new TreeMap<>();
    try (Stream<Path> paths = Files.walk(root)) {
      for (Path path : paths.toList()) {
        contents.put(
            root.relativize(path).toString(),
            Files.isDirectory(path)
                ? "folder"
                : HexFormat.of().formatHex(Files.readAllBytes(path)));
      }
    }
    return contents;
  }

  private static TemplateInfo template() {
    List<Placeholder> placeholders =
        Stream.of("{Title}", "{Text}")
            .map(
                name ->
                    new Placeholder(
                        name,
                        Optional.of(new BoxSize(640, 360, 36)),
                        Optional.of("Century Gothic")))
            .toList();
    return new TemplateInfo(
        "t1",
        List.of(
            new TemplateSlide(
                "s1", List.of("autoppt:title-text 2"), placeholders, Set.of("Century Gothic")),
            new TemplateSlide(
                "s2", List.of("autoppt:hymn-background"), placeholders, Set.of("Century Gothic"))),
        List.of(),
        List.of());
  }
}
