package autoppt.core.secrets;

import autoppt.core.config.SafeParsing;
import autoppt.core.config.SchemaVersionReader;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import autoppt.core.log.Redactor;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * secrets.json in the app-data folder, written only here through {@link PrivateFiles} (S1). Every
 * value read is registered with the {@link Redactor} before any key is returned, and every value
 * saved before it is written.
 */
public final class FileSecretStore implements SecretStore {

  private static final Logger LOG = LoggerFactory.getLogger(FileSecretStore.class);
  private static final int KNOWN_VERSION = 1;

  private final Path file;
  private final PrivateFiles files;
  private final Redactor redactor;
  private final SchemaVersionReader reader = new SchemaVersionReader();

  public FileSecretStore(AppDataLocation location, PrivateFiles files, Redactor redactor) {
    this.file = location.secretsFile();
    this.files = files;
    this.redactor = redactor;
  }

  @Override
  public synchronized Optional<Secrets> load() {
    if (!Files.isRegularFile(file)) {
      return Optional.empty();
    }
    try {
      JsonNode root =
          reader.readJson(Files.readString(file, StandardCharsets.UTF_8), KNOWN_VERSION);
      root.properties().forEach(e -> redactor.register(e.getValue().asText()));
      SetupKeys keys =
          new SetupKeys(
              root.path("googleClientId").asText(),
              root.path("googleClientSecret").asText(),
              root.path("esvKey").asText(),
              root.path("libraryToken").asText(),
              root.path("libraryRepository").asText());
      String refresh = root.path("googleRefreshToken").asText("");
      return Optional.of(
          new Secrets(keys, refresh.isBlank() ? Optional.empty() : Optional.of(refresh)));
    } catch (IOException | PortFailure | IllegalArgumentException e) {
      LOG.warn("secrets unreadable class={}", e.getClass().getName());
      return Optional.empty();
    }
  }

  @Override
  public synchronized void saveKeys(SetupKeys keys) throws IOException, PortFailure {
    refuseTooNewFile();
    write(new Secrets(keys, load().flatMap(Secrets::googleRefreshToken)));
  }

  @Override
  public synchronized void saveRefreshToken(String refreshToken) throws IOException, PortFailure {
    refuseTooNewFile();
    Secrets saved = load().orElseThrow(() -> new IOException("no saved keys"));
    write(new Secrets(saved.keys(), Optional.of(refreshToken)));
  }

  @Override
  public synchronized void removeRefreshToken() throws IOException, PortFailure {
    refuseTooNewFile();
    Optional<Secrets> saved = load();
    if (saved.isPresent()) {
      write(new Secrets(saved.get().keys(), Optional.empty()));
    }
  }

  /**
   * A secrets.json written by a newer app is never replaced: {@link #load()} treats it as nothing
   * saved, so without this check a save would overwrite keys this app cannot read. A missing or
   * broken file may be written.
   */
  private void refuseTooNewFile() throws PortFailure {
    if (!Files.isRegularFile(file)) {
      return;
    }
    try {
      reader.readJson(Files.readString(file, StandardCharsets.UTF_8), KNOWN_VERSION);
    } catch (PortFailure failure) {
      if (failure.kind() == Kind.NeedsAppUpdate) {
        LOG.warn("secrets file is too new, not overwritten code={}", failure.code());
        throw new PortFailure(Kind.NeedsAppUpdate, "SECRETS_TOO_NEW");
      }
    } catch (IOException | IllegalArgumentException e) {
      // Unreadable: a broken file may be replaced by a fresh save.
    }
  }

  private void write(Secrets secrets) throws IOException {
    SetupKeys keys = secrets.keys();
    ObjectNode root = SafeParsing.json().createObjectNode();
    root.put("schemaVersion", KNOWN_VERSION);
    root.put("googleClientId", keys.googleClientId());
    root.put("googleClientSecret", keys.googleClientSecret());
    root.put("esvKey", keys.esvKey());
    root.put("libraryToken", keys.libraryToken());
    root.put("libraryRepository", keys.libraryRepository());
    secrets.googleRefreshToken().ifPresent(token -> root.put("googleRefreshToken", token));
    root.properties().forEach(e -> redactor.register(e.getValue().asText()));
    files.writeAtomically(
        file, SafeParsing.json().writerWithDefaultPrettyPrinter().writeValueAsBytes(root));
  }
}
