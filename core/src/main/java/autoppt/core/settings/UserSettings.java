package autoppt.core.settings;

import autoppt.core.config.SafeParsing;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * settings.json (contract C9): the user's name (U2), and the theme, the delete-last-week option,
 * the window size and position and the schedule name suggestions (U4; Changed 2026-12-25,
 * u4-service-builder code-generation, Step 5). Every save keeps every other key in the file, known
 * or not, unchanged (review A-02). The file carries no version number (changed 2026-12-06, S11). A
 * missing or unreadable value reads as its default; an unreadable file is replaced at the next
 * save. Every write is a temporary file and a rename through {@link PrivateFiles} (NFR11, S3).
 *
 * <p>Not final only so the app's tests can wrap it and check that it is never called on the UI
 * thread (review R8-08); nothing in the app extends it.
 */
public class UserSettings {

  /** The most name suggestions kept (functional-spec R27). */
  public static final int MOST_SUGGESTIONS = 30;

  /** The app's two themes (R25). Light when none is saved. */
  public enum Theme {
    LIGHT("light"),
    DARK("dark");

    private final String written;

    Theme(String written) {
      this.written = written;
    }
  }

  /** The main window's size and position on the screen, in pixels (W1, W5 step 4). */
  public record WindowBounds(int x, int y, int width, int height) {
    public WindowBounds {
      if (width <= 0 || height <= 0) {
        throw new IllegalArgumentException("a window has a size");
      }
    }
  }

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
    update(root -> root.put("userName", name));
  }

  /** The saved theme; light when none is saved or the value is not one the app knows. */
  public Theme theme() {
    String saved = readRoot().map(root -> root.path("theme").asText("")).orElse("");
    return saved.equals(Theme.DARK.written) ? Theme.DARK : Theme.LIGHT;
  }

  /** Saves the theme (R25). */
  public void saveTheme(Theme theme) throws IOException {
    update(root -> root.put("theme", theme.written));
  }

  /** "Delete last week's slides when I make new ones"; on when none is saved (C9). */
  public boolean deleteLastWeeks() {
    return readRoot()
        .map(root -> root.get("deleteLastWeeks"))
        .filter(JsonNode::isBoolean)
        .map(JsonNode::asBoolean)
        .orElse(true);
  }

  /** Saves the delete-last-week option (W9 step 2). */
  public void saveDeleteLastWeeks(boolean on) throws IOException {
    update(root -> root.put("deleteLastWeeks", on));
  }

  /** The saved window size and position; empty when none is saved or it is not a whole one. */
  public Optional<WindowBounds> windowBounds() {
    Optional<JsonNode> saved = readRoot().map(root -> root.path("windowBounds"));
    if (saved.isEmpty() || !saved.get().isObject()) {
      return Optional.empty();
    }
    JsonNode node = saved.get();
    for (String field : List.of("x", "y", "width", "height")) {
      if (!node.path(field).isInt()) {
        return Optional.empty();
      }
    }
    int width = node.get("width").asInt();
    int height = node.get("height").asInt();
    if (width <= 0 || height <= 0) {
      return Optional.empty();
    }
    return Optional.of(
        new WindowBounds(node.get("x").asInt(), node.get("y").asInt(), width, height));
  }

  /** Saves the window size and position (W5 step 4). */
  public void saveWindowBounds(WindowBounds bounds) throws IOException {
    update(
        root -> {
          ObjectNode node = root.putObject("windowBounds");
          node.put("x", bounds.x());
          node.put("y", bounds.y());
          node.put("width", bounds.width());
          node.put("height", bounds.height());
        });
  }

  /** The names used before, newest first; empty when none is saved (R27). */
  public List<String> nameSuggestions() {
    Optional<JsonNode> saved = readRoot().map(root -> root.path("nameSuggestions"));
    List<String> names = new ArrayList<>();
    if (saved.isPresent() && saved.get().isArray()) {
      for (JsonNode name : saved.get()) {
        if (name.isTextual() && !name.asText().isBlank()) {
          names.add(name.asText().strip());
        }
      }
    }
    return List.copyOf(names);
  }

  /**
   * Adds the names of a finished run to the front of the suggestions, in the order given (R27). A
   * name already there moves to the front, compared without case and surrounding spaces, with the
   * spelling just used; empty names are not kept; only {@link #MOST_SUGGESTIONS} are kept.
   */
  public synchronized void addSuggestions(List<String> typed) throws IOException {
    List<String> names = new ArrayList<>();
    for (String name : typed) {
      add(names, name == null ? "" : name.strip());
    }
    if (names.isEmpty()) {
      return;
    }
    for (String earlier : nameSuggestions()) {
      add(names, earlier);
    }
    List<String> kept = names.subList(0, Math.min(names.size(), MOST_SUGGESTIONS));
    update(
        root -> {
          ArrayNode array = root.putArray("nameSuggestions");
          kept.forEach(array::add);
        });
  }

  /** Adds a name at the end unless it is empty or already in the list. */
  private static void add(List<String> names, String name) {
    if (!name.isEmpty() && names.stream().noneMatch(name::equalsIgnoreCase)) {
      names.add(name);
    }
  }

  /**
   * Reads the file, changes it and writes it back, keeping every other key. One change at a time,
   * so two saves from different threads (a run's name suggestions and the closing save of the
   * window place) never lose each other's change (Changed 2026-12-25, u4-service-builder
   * code-generation, after its review).
   */
  private synchronized void update(Consumer<ObjectNode> change) throws IOException {
    ObjectNode root = readRoot().orElseGet(SafeParsing.json()::createObjectNode);
    change.accept(root);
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
