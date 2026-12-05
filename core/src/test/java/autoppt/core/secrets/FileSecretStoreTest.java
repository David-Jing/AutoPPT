package autoppt.core.secrets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@U2
class FileSecretStoreTest {

  static final SetupKeys KEYS =
      new SetupKeys(
          "client-id-1", "client-secret-1", "esv-key-1", "library-token-1", "owner/AutoPPTData");

  private static final String TOO_NEW = "{\"schemaVersion\":2,\"futureField\":\"keep-me\"}";

  /**
   * The two files allowed to name the secrets file: the one that knows the path, and its writer.
   */
  private static final List<String> ALLOWED =
      List.of("AppDataLocation.java", "FileSecretStore.java");

  private static final Pattern COMMENTS = Pattern.compile("(?s)/\\*.*?\\*/|//[^\\n]*");
  private static final Pattern NAMES_THE_FILE =
      Pattern.compile("secretsFile\\s*\\(|\"secrets\\.json\"|\"secrets\"\\s*\\+");

  @TempDir Path temp;
  private AppDataLocation location;
  private final Redactor redactor = new Redactor();
  private FileSecretStore store;

  @BeforeEach
  void setUp() throws IOException {
    location = AppDataLocation.at(temp.resolve("AutoPPT"));
    PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
    files.createFolders();
    store = new FileSecretStore(location, files, redactor);
  }

  @Test
  void noFileMeansNothingSaved() {
    assertThat(store.load()).isEmpty();
  }

  @Test
  void savedKeysAreLoadedBack() throws Exception {
    store.saveKeys(KEYS);

    assertThat(store.load()).contains(new Secrets(KEYS, Optional.empty()));
    assertThat(Files.readString(location.secretsFile())).contains("\"schemaVersion\" : 1");
  }

  @Test
  void refreshTokenIsAddedAndRemovedKeepingTheKeys() throws Exception {
    store.saveKeys(KEYS);

    store.saveRefreshToken("refresh-token-1");
    assertThat(store.load().orElseThrow().googleRefreshToken()).contains("refresh-token-1");

    store.removeRefreshToken();
    assertThat(store.load()).contains(new Secrets(KEYS, Optional.empty()));
  }

  @Test
  void newKeysKeepASavedRefreshToken() throws Exception {
    store.saveKeys(KEYS);
    store.saveRefreshToken("refresh-token-1");

    store.saveKeys(new SetupKeys("c2", "s2xx", "e2xx", "t2xx", "owner/repo"));

    assertThat(store.load().orElseThrow().googleRefreshToken()).contains("refresh-token-1");
  }

  @Test
  void everyLoadedValueIsRegisteredWithTheRedactor() throws IOException {
    Files.writeString(
        location.secretsFile(),
        "{\"schemaVersion\":1,\"googleClientId\":\"cid-777\",\"googleClientSecret\":\"secret-777\","
            + "\"esvKey\":\"esv-777\",\"libraryToken\":\"lib-777\",\"libraryRepository\":\"o/r-777\","
            + "\"googleRefreshToken\":\"rt-777\"}");

    store.load();

    assertThat(redactor.redact("secret-777 esv-777 lib-777 rt-777"))
        .isEqualTo("[removed] [removed] [removed] [removed]");
  }

  @Test
  void tooNewOrBrokenFileCountsAsNothingSaved() throws IOException {
    Files.writeString(location.secretsFile(), "{\"schemaVersion\":2}");
    assertThat(store.load()).isEmpty();

    Files.writeString(location.secretsFile(), "not json");
    assertThat(store.load()).isEmpty();
  }

  @Test
  void aTooNewFileIsNeverOverwritten() throws IOException {
    Files.writeString(location.secretsFile(), TOO_NEW);

    assertNeedsAppUpdate(() -> store.saveKeys(KEYS));
    assertNeedsAppUpdate(() -> store.saveRefreshToken("refresh-token-1"));
    assertNeedsAppUpdate(() -> store.removeRefreshToken());
    assertThat(Files.readString(location.secretsFile())).isEqualTo(TOO_NEW);
  }

  private static final String WITH_UNKNOWN_KEYS =
      "{\"schemaVersion\":1,\"googleClientId\":\"old-id\",\"googleClientSecret\":\"old-secret\","
          + "\"esvKey\":\"old-esv\",\"libraryToken\":\"old-token\","
          + "\"libraryRepository\":\"o/r\",\"futureFlag\":true,"
          + "\"futureNested\":{\"list\":[1,\"two\",null],\"note\":\"kept as is\"}}";

  private JsonNode savedFile() throws IOException {
    return new ObjectMapper().readTree(Files.readString(location.secretsFile()));
  }

  @Test
  void everySaveKeepsTheKeysThisAppDoesNotKnow() throws Exception {
    Files.writeString(location.secretsFile(), WITH_UNKNOWN_KEYS);
    JsonNode nested = new ObjectMapper().readTree(WITH_UNKNOWN_KEYS).get("futureNested");

    store.saveKeys(KEYS);
    assertThat(savedFile().get("futureNested")).isEqualTo(nested);
    assertThat(savedFile().get("futureFlag").asBoolean()).isTrue();
    assertThat(savedFile().get("esvKey").asText()).isEqualTo("esv-key-1");

    store.saveRefreshToken("refresh-token-1");
    assertThat(savedFile().get("futureNested")).isEqualTo(nested);

    store.removeRefreshToken();
    assertThat(savedFile().has("googleRefreshToken")).isFalse();
    assertThat(savedFile().get("futureNested")).isEqualTo(nested);
    assertThat(store.load()).contains(new Secrets(KEYS, Optional.empty()));
  }

  /** Unknown keys holding secret strings at several depths, in objects and arrays (R5a-01). */
  private static final String WITH_NESTED_SECRETS =
      "{\"schemaVersion\":1,\"googleClientId\":\"old-id\",\"googleClientSecret\":\"old-secret\","
          + "\"esvKey\":\"old-esv\",\"libraryToken\":\"old-token\","
          + "\"libraryRepository\":\"o/r\","
          + "\"futureKeys\":{\"apiKey\":\"nested-secret-901\","
          + "\"more\":[\"array-secret-902\",{\"deep\":\"deep-secret-903\"}]}}";

  private static final String NESTED = "nested-secret-901 array-secret-902 deep-secret-903";
  private static final String NESTED_REMOVED = "[removed] [removed] [removed]";

  @Test
  void secretsNestedInUnknownKeysAreRegisteredOnLoad() throws IOException {
    Files.writeString(location.secretsFile(), WITH_NESTED_SECRETS);

    store.load();

    assertThat(redactor.redact(NESTED)).isEqualTo(NESTED_REMOVED);
  }

  @Test
  void secretsNestedInUnknownKeysAreRegisteredOnEveryRewrite() throws Exception {
    List<ThrowingStoreCall> rewrites =
        List.of(
            s -> s.saveKeys(KEYS),
            s -> s.saveRefreshToken("refresh-token-1"),
            SecretStore::removeRefreshToken);
    for (ThrowingStoreCall rewrite : rewrites) {
      Files.writeString(location.secretsFile(), WITH_NESTED_SECRETS);
      Redactor fresh = new Redactor();
      PrivateFiles files = new PrivateFiles(location, PlatformPermissions.forThisSystem());
      FileSecretStore other = new FileSecretStore(location, files, fresh);

      rewrite.call(other);

      assertThat(fresh.redact(NESTED)).isEqualTo(NESTED_REMOVED);
      assertThat(savedFile().at("/futureKeys/more/1/deep").asText()).isEqualTo("deep-secret-903");
    }
  }

  @FunctionalInterface
  private interface ThrowingStoreCall {
    void call(SecretStore store) throws Exception;
  }

  @Test
  void aRewriteUsesThisAppsOwnVersionAndABrokenFileKeepsNothing() throws Exception {
    Files.writeString(location.secretsFile(), WITH_UNKNOWN_KEYS);
    store.saveKeys(KEYS);
    assertThat(savedFile().get("schemaVersion").asInt()).isEqualTo(1);

    Files.writeString(location.secretsFile(), "{\"futureFlag\":true, not json");
    store.saveKeys(KEYS);
    assertThat(savedFile().has("futureFlag")).isFalse();
    assertThat(savedFile().get("schemaVersion").asInt()).isEqualTo(1);
  }

  @Test
  void aBrokenFileIsReplacedByAFreshSave() throws Exception {
    Files.writeString(location.secretsFile(), "not json");

    store.saveKeys(KEYS);

    assertThat(store.load()).contains(new Secrets(KEYS, Optional.empty()));
  }

  @Test
  void onlyFileSecretStoreWritesTheSecretsFile() throws IOException {
    List<Path> namers = new ArrayList<>();
    for (Path sources : productionSourceFolders()) {
      try (Stream<Path> paths = Files.walk(sources)) {
        paths
            .filter(p -> p.toString().endsWith(".java"))
            .filter(p -> !ALLOWED.contains(p.getFileName().toString()))
            .filter(p -> namesTheSecretsFile(read(p)))
            .forEach(namers::add);
      }
    }
    assertThat(namers).isEmpty();
  }

  @Test
  void theScanCatchesCodeThatBuildsThePathItself() {
    assertThat(namesTheSecretsFile("Path p = location.root().resolve(\"secrets.json\");")).isTrue();
    assertThat(namesTheSecretsFile("Path p = root.resolve(\"secrets\" + \".json\");")).isTrue();
    assertThat(namesTheSecretsFile("var f = location.secretsFile();")).isTrue();
    assertThat(namesTheSecretsFile("/** Reads secrets.json. */ class A {}")).isFalse();
    assertThat(namesTheSecretsFile("// uses \"secrets.json\"\nclass A {}")).isFalse();
  }

  private static boolean namesTheSecretsFile(String source) {
    return NAMES_THE_FILE.matcher(COMMENTS.matcher(source).replaceAll("")).find();
  }

  /** Every module's production sources; the test runs with the core module as its folder. */
  private static List<Path> productionSourceFolders() {
    List<Path> folders = new ArrayList<>();
    for (String module : List.of("core", "google", "esv", "library", "app")) {
      Path folder = Path.of("..", module, "src", "main", "java");
      if (Files.isDirectory(folder)) {
        folders.add(folder);
      }
    }
    assertThat(folders).isNotEmpty();
    return folders;
  }

  private static void assertNeedsAppUpdate(ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.kind()).isEqualTo(Kind.NeedsAppUpdate));
  }

  private static String read(Path path) {
    try {
      return Files.readString(path);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
