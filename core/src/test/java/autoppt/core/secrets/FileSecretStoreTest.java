package autoppt.core.secrets;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.testing.U2;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@U2
class FileSecretStoreTest {

  static final SetupKeys KEYS =
      new SetupKeys(
          "client-id-1", "client-secret-1", "esv-key-1", "library-token-1", "owner/AutoPPTData");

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
  void savedKeysAreLoadedBack() throws IOException {
    store.saveKeys(KEYS);

    assertThat(store.load()).contains(new Secrets(KEYS, Optional.empty()));
    assertThat(Files.readString(location.secretsFile())).contains("\"schemaVersion\" : 1");
  }

  @Test
  void refreshTokenIsAddedAndRemovedKeepingTheKeys() throws IOException {
    store.saveKeys(KEYS);

    store.saveRefreshToken("refresh-token-1");
    assertThat(store.load().orElseThrow().googleRefreshToken()).contains("refresh-token-1");

    store.removeRefreshToken();
    assertThat(store.load()).contains(new Secrets(KEYS, Optional.empty()));
  }

  @Test
  void newKeysKeepASavedRefreshToken() throws IOException {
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
  void onlyFileSecretStoreWritesTheSecretsFile() throws IOException {
    Path sources = Path.of("src/main/java");
    try (Stream<Path> paths = Files.walk(sources)) {
      var writers =
          paths
              .filter(p -> p.toString().endsWith(".java"))
              .filter(p -> !p.getFileName().toString().equals("FileSecretStore.java"))
              // AppDataLocation only names the path.
              .filter(p -> !p.getFileName().toString().equals("AppDataLocation.java"))
              .filter(p -> read(p).contains("secretsFile()"))
              .toList();
      assertThat(writers).isEmpty();
    }
  }

  private static String read(Path path) {
    try {
      return Files.readString(path);
    } catch (IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }
}
