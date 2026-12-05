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
 * saved before it is written. A rewrite keeps every key this app does not know, unchanged, and is
 * written with this app's own {@code schemaVersion}; a file newer than the app is never rewritten
 * (contract C8 and the versioning policy; changed 2026-12-05, review A-02, verification P-2).
 */
public final class FileSecretStore implements SecretStore {

  private static final Logger LOG = LoggerFactory.getLogger(FileSecretStore.class);
  private static final int KNOWN_VERSION = 1;

  private final Path file;
  private final PrivateFiles files;
  private final Redactor redactor;
  private final SchemaVersionReader reader = new SchemaVersionReader();

  /** The store for {@code location}'s secrets.json; values are registered with {@code redactor}. */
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
      registerEveryString(root);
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

  /**
   * The saved file's fields when it can be read with a version this app knows, so a rewrite keeps
   * every key it does not know (contract C8, review A-02); otherwise an empty object. A too-new
   * file never reaches here: {@link #refuseTooNewFile()} runs first.
   */
  private ObjectNode existingFields() {
    if (!Files.isRegularFile(file)) {
      return SafeParsing.json().createObjectNode();
    }
    try {
      JsonNode root =
          reader.readJson(Files.readString(file, StandardCharsets.UTF_8), KNOWN_VERSION);
      return root instanceof ObjectNode object
          ? object.deepCopy()
          : SafeParsing.json().createObjectNode();
    } catch (IOException | PortFailure | IllegalArgumentException e) {
      return SafeParsing.json().createObjectNode();
    }
  }

  /**
   * Registers every string value in the tree with the {@link Redactor}, at any depth, in objects
   * and arrays alike, so a secret kept in a key this app does not know is still removed from logs
   * (contract C8; review R5a-01). Numbers, booleans and nulls are not secrets and are skipped. The
   * depth is bounded by the safe parser's nesting limit.
   */
  private void registerEveryString(JsonNode node) {
    if (node.isTextual()) {
      redactor.register(node.textValue());
    } else if (node.isContainerNode()) {
      node.forEach(this::registerEveryString);
    }
  }

  /**
   * Writes the keys over the saved file's fields. A local file, so it is written with this app's
   * own {@code schemaVersion} (contract versioning policy, verification P-2); unknown keys stay as
   * they were.
   */
  private void write(Secrets secrets) throws IOException {
    SetupKeys keys = secrets.keys();
    ObjectNode root = existingFields();
    root.put("schemaVersion", KNOWN_VERSION);
    root.put("googleClientId", keys.googleClientId());
    root.put("googleClientSecret", keys.googleClientSecret());
    root.put("esvKey", keys.esvKey());
    root.put("libraryToken", keys.libraryToken());
    root.put("libraryRepository", keys.libraryRepository());
    if (secrets.googleRefreshToken().isPresent()) {
      root.put("googleRefreshToken", secrets.googleRefreshToken().get());
    } else {
      root.remove("googleRefreshToken");
    }
    registerEveryString(root);
    files.writeAtomically(
        file, SafeParsing.json().writerWithDefaultPrettyPrinter().writeValueAsBytes(root));
  }
}
