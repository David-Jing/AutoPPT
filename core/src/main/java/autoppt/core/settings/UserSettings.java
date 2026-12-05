package autoppt.core.settings;

import autoppt.core.config.SafeParsing;
import autoppt.core.config.SchemaVersionReader;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * settings.json (contract C9). U2 holds the user's name only; U4 adds the other settings, so every
 * other key in the file, known or not, is kept unchanged when the name is saved (review A-02). As a
 * local file it is written with this app's own {@code schemaVersion}, and a file with a higher
 * {@code schemaVersion} than the app knows is never overwritten (verification P-2). An unreadable
 * file is replaced.
 *
 * <p>Not final only so the app's tests can wrap it and check that it is never called on the UI
 * thread (review R8-08); nothing in the app extends it.
 */
public class UserSettings {

  private static final int KNOWN_VERSION = 1;

  private final Path file;
  private final PrivateFiles files;
  private final SchemaVersionReader reader = new SchemaVersionReader();

  /** The settings in {@code location}'s settings.json, written through {@code files}. */
  public UserSettings(AppDataLocation location, PrivateFiles files) {
    this.file = location.settingsFile();
    this.files = files;
  }

  /** The saved name, or empty when none is saved or the file cannot be read. */
  public Optional<String> name() {
    try {
      return readRoot()
          .map(root -> root.path("userName").asText("").strip())
          .filter(n -> !n.isEmpty());
    } catch (PortFailure | IOException e) {
      return Optional.empty();
    }
  }

  /** Saves the typed name, trimmed; a blank name is refused. */
  public void saveName(String typedName) throws IOException {
    String name = typedName == null ? "" : typedName.strip();
    if (name.isEmpty()) {
      throw new IllegalArgumentException("the name is empty");
    }
    ObjectNode root;
    try {
      root = readRoot().map(ObjectNode.class::cast).orElseGet(SafeParsing.json()::createObjectNode);
    } catch (PortFailure failure) {
      if (failure.kind() == Kind.NeedsAppUpdate) {
        throw new IOException("settings.json is from a newer version of AutoPPT", failure);
      }
      root = SafeParsing.json().createObjectNode();
    }
    root.put("schemaVersion", KNOWN_VERSION);
    root.put("userName", name);
    files.writeAtomically(
        file, SafeParsing.json().writerWithDefaultPrettyPrinter().writeValueAsBytes(root));
  }

  private Optional<JsonNode> readRoot() throws PortFailure, IOException {
    if (!Files.isRegularFile(file)) {
      return Optional.empty();
    }
    return Optional.of(
        reader.readJson(Files.readString(file, StandardCharsets.UTF_8), KNOWN_VERSION));
  }
}
