package autoppt.core.settings;

import autoppt.core.config.SafeParsing;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * settings.json (contract C9). U2 holds the user's name only; U4 adds the other settings, so every
 * other key in the file, known or not, is kept unchanged when the name is saved (review A-02). The
 * file carries no version number (changed 2026-12-06, S11). An unreadable file is replaced.
 *
 * <p>Not final only so the app's tests can wrap it and check that it is never called on the UI
 * thread (review R8-08); nothing in the app extends it.
 */
public class UserSettings {

  private final Path file;
  private final PrivateFiles files;

  /** The settings in {@code location}'s settings.json, written through {@code files}. */
  public UserSettings(AppDataLocation location, PrivateFiles files) {
    this.file = location.settingsFile();
    this.files = files;
  }

  /** The saved name, or empty when none is saved or the file cannot be read. */
  public Optional<String> name() {
    return readRoot()
        .map(root -> root.path("userName").asText("").strip())
        .filter(n -> !n.isEmpty());
  }

  /** Saves the typed name, trimmed; a blank name is refused. */
  public void saveName(String typedName) throws IOException {
    String name = typedName == null ? "" : typedName.strip();
    if (name.isEmpty()) {
      throw new IllegalArgumentException("the name is empty");
    }
    ObjectNode root = readRoot().orElseGet(SafeParsing.json()::createObjectNode);
    root.put("userName", name);
    files.writeAtomically(
        file, SafeParsing.json().writerWithDefaultPrettyPrinter().writeValueAsBytes(root));
  }

  /** The saved file's fields, or empty when it is missing, unreadable or not an object. */
  private Optional<ObjectNode> readRoot() {
    if (!Files.isRegularFile(file)) {
      return Optional.empty();
    }
    try {
      return Optional.of(
              SafeParsing.json().readTree(Files.readString(file, StandardCharsets.UTF_8)))
          .filter(JsonNode::isObject)
          .map(ObjectNode.class::cast);
    } catch (IOException | IllegalArgumentException e) {
      return Optional.empty();
    }
  }
}
