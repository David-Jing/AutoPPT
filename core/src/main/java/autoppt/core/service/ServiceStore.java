package autoppt.core.service;

import autoppt.core.config.SafeParsing;
import autoppt.core.dates.ServiceDate;
import autoppt.core.dates.ServiceDates;
import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.RowId;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeType;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * service.json, the service being built (contract C9; functional-spec R4, R5, W5; security-design
 * S3). Added 2026-12-25, u4-service-builder code-generation, Step 12. Changed 2026-12-25,
 * u4-service-builder code-generation, review-01.
 *
 * <p>The file holds {@code serviceDate} and {@code rows}; each row has {@code id}, {@code type} and
 * {@code settings}. Every key this app does not know, at the top, in a row or in its settings, is
 * read and written back unchanged. Unknown settings keys are kept in the row's unknown keys under
 * {@code "settings"}. Every write is a temporary file and a rename through {@link PrivateFiles}, so
 * a failed write keeps the previous good file. Only file names are logged.
 *
 * <p>Not final only so the app's tests can use an in-memory store ({@code FakeServiceStore});
 * nothing in the app extends it.
 */
public class ServiceStore {

  private static final Logger LOG = LoggerFactory.getLogger(ServiceStore.class);
  private static final ObjectMapper JSON = SafeParsing.json();

  private static final Set<String> ROW_KEYS = Set.of("id", "type", "settings");
  private static final Set<String> TOP_KEYS = Set.of("serviceDate", "rows");
  // hymnEdit added 2026-12-29, u5-hymns-and-sharing code-generation, Step 3.
  private static final Set<String> SETTINGS_KEYS =
      Set.of(
          "title",
          "passage",
          "hymnId",
          "hymnCopy",
          "hymnEdit",
          "items",
          "text",
          "source",
          "names",
          "speaker");
  private static final String SETTINGS = "settings";
  // The settings keys that hold text. (Changed 2026-12-26, u4-service-builder code-generation,
  // review-03.)
  private static final List<String> TEXT_KEYS =
      List.of("title", "passage", "hymnId", "text", "source", "speaker");

  /** A file that does not hold a service. */
  private static final class Unreadable extends Exception {
    private static final long serialVersionUID = 1L;

    Unreadable() {
      super(null, null, false, false);
    }
  }

  private final Path file;
  private final PrivateFiles files;
  private final BiConsumer<Level, String> log;

  /** The service file in {@code location}, written through {@code files}. */
  public ServiceStore(AppDataLocation location, PrivateFiles files) {
    this(location, files, (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** For tests: the log lines go to {@code log}. */
  ServiceStore(AppDataLocation location, PrivateFiles files, BiConsumer<Level, String> log) {
    this.file = location.serviceFile();
    this.files = files;
    this.log = log;
  }

  /**
   * The saved service (W1 step 1): none when there is no file; the service as left when it reads. A
   * file that cannot be read or does not hold a service is deleted when possible, and the result
   * says that a new service starts (R5); one that cannot be deleted is overwritten by the next
   * save. A row with no id or type is dropped and logged by its place in the list. A value dropped
   * from a row that loads is logged by the row's place and its key, never the value. (Changed
   * 2026-12-26, u4-service-builder code-generation, review-02.)
   */
  public ServiceLoad load() {
    if (!Files.isRegularFile(file)) {
      return ServiceLoad.none();
    }
    try {
      return ServiceLoad.loaded(parse(Files.readString(file, StandardCharsets.UTF_8)));
    } catch (IOException | Unreadable e) {
      return startFresh();
    }
  }

  /** Deletes the file that could not be opened, if it can be, and logs whether it went. */
  private ServiceLoad startFresh() {
    boolean deleted = true;
    try {
      Files.deleteIfExists(file);
    } catch (IOException e) {
      deleted = false;
      log.accept(
          Level.WARN, "service file not deleted file=service.json class=" + e.getClass().getName());
    }
    log.accept(Level.WARN, "service file unreadable file=service.json deleted=" + deleted);
    return ServiceLoad.startedFresh();
  }

  /** Writes the whole service (W5); the previous good file survives a failure (NFR11.1). */
  public void save(ServiceSnapshot service) throws IOException {
    files.writeAtomically(
        file, JSON.writerWithDefaultPrettyPrinter().writeValueAsBytes(write(service)));
  }

  // Reading.

  private ServiceSnapshot parse(String content) throws Unreadable {
    JsonNode root;
    try {
      root = JSON.readTree(content);
    } catch (IOException | IllegalArgumentException e) {
      throw new Unreadable();
    }
    if (root == null || !root.isObject() || !root.path("rows").isArray()) {
      throw new Unreadable();
    }
    LocalDate date;
    try {
      date = LocalDate.parse(root.path("serviceDate").asText(""));
    } catch (DateTimeParseException e) {
      throw new Unreadable();
    }
    List<RowSnapshot> rows = new ArrayList<>();
    int index = 0;
    for (JsonNode node : root.get("rows")) {
      Set<String> dropped = new LinkedHashSet<>();
      Optional<RowSnapshot> row = row(node, dropped);
      if (row.isPresent()) {
        rows.add(row.get());
      } else {
        log.accept(Level.WARN, "service row dropped file=service.json index=" + index);
      }
      // One line for each key, never the value (Changed 2026-12-26, u4-service-builder
      // code-generation, review-02).
      String line = "service value dropped file=service.json index=" + index + " key=";
      dropped.forEach(key -> log.accept(Level.WARN, line + key));
      index++;
    }
    ServiceDate serviceDate = new ServiceDate(date, date.plusWeeks(1), ServiceDates.text(date));
    return new ServiceSnapshot(serviceDate, rows, unknown(root, TOP_KEYS));
  }

  /**
   * One row, or empty when it is not an object or has no id or no type. For a row that loads, each
   * key under which a value was dropped is added to {@code dropped}: a settings value that is not
   * an object, an items or names entry that is not text, a hymnCopy block line that is not text,
   * and any value of the wrong type under a settings or hymnCopy key the app knows (everything
   * inside hymnCopy counts as hymnCopy). A missing key or a null value under those keys is not
   * added. (Changed 2026-12-26, u4-service-builder code-generation, review-03.) A hymnEdit is read
   * as {@link #hymnEdit} says (added 2026-12-29, u5-hymns-and-sharing code-generation, Step 3).
   */
  private static Optional<RowSnapshot> row(JsonNode node, Set<String> dropped) {
    String id = text(node, "id");
    String type = text(node, "type");
    if (!node.isObject() || id.isBlank() || type.isBlank()) {
      return Optional.empty();
    }
    JsonNode settings = node.path(SETTINGS);
    if (node.has(SETTINGS) && !settings.isObject()) {
      dropped.add(SETTINGS);
    }
    // Log lines only; what loads is decided below. (Changed 2026-12-26, u4-service-builder
    // code-generation, review-03.)
    for (String key : TEXT_KEYS) {
      noteWrongType(settings.path(key), JsonNodeType.STRING, key, dropped);
    }
    noteWrongType(settings.path("hymnCopy"), JsonNodeType.OBJECT, "hymnCopy", dropped);
    noteWrongType(settings.path("hymnEdit"), JsonNodeType.OBJECT, "hymnEdit", dropped);
    noteWrongType(settings.path("items"), JsonNodeType.ARRAY, "items", dropped);
    noteWrongType(settings.path("names"), JsonNodeType.OBJECT, "names", dropped);
    Map<String, Object> unknownKeys = unknown(node, ROW_KEYS);
    Map<String, Object> unknownSettings = unknown(settings, SETTINGS_KEYS);
    if (!unknownSettings.isEmpty()) {
      unknownKeys.put(SETTINGS, unknownSettings);
    }
    String hymnId = text(settings, "hymnId");
    return Optional.of(
        new RowSnapshot(
            new RowId(id),
            type,
            text(settings, "title"),
            text(settings, "passage"),
            hymnId.isBlank() ? Optional.empty() : Optional.of(hymnId),
            hymnCopy(settings.path("hymnCopy"), dropped),
            hymnEdit(settings.path("hymnEdit"), dropped),
            strings(settings.path("items"), "items", dropped),
            text(settings, "text"),
            text(settings, "source"),
            names(settings.path("names"), dropped),
            text(settings, "speaker"),
            unknownKeys));
  }

  private static Optional<HymnCopy> hymnCopy(JsonNode node, Set<String> dropped) {
    if (!node.isObject()) {
      return Optional.empty();
    }
    // (Changed 2026-12-26, u4-service-builder code-generation, review-03.)
    noteWrongType(node.path("title"), JsonNodeType.STRING, "hymnCopy", dropped);
    noteWrongType(node.path("blocks"), JsonNodeType.ARRAY, "hymnCopy", dropped);
    List<HymnBlock> blocks = new ArrayList<>();
    JsonNode list = node.path("blocks");
    // Only a list is read; an object's values are not taken as blocks (Changed 2026-12-26,
    // u4-service-builder code-generation, review-03).
    for (JsonNode block : list.isArray() ? list : JSON.createArrayNode()) {
      noteWrongType(block, JsonNodeType.ARRAY, "hymnCopy", dropped);
      blocks.add(new HymnBlock(strings(block, "hymnCopy", dropped)));
    }
    return Optional.of(new HymnCopy(text(node, "title"), blocks));
  }

  /**
   * The local edit, or none. An object with no lyrics text, or with neither a basedOnSha nor a
   * title text, is dropped. With a basedOnSha the edit is of a shared hymn, so a title beside it is
   * dropped and the typed lyrics stay. Keys inside it that the app does not know are not kept, as
   * the object is the app's own data. Every drop adds hymnEdit to {@code dropped}. (Added
   * 2026-12-29, u5-hymns-and-sharing code-generation, Step 3.)
   */
  private static Optional<LocalHymnEdit> hymnEdit(JsonNode node, Set<String> dropped) {
    if (!node.isObject()) {
      return Optional.empty();
    }
    noteWrongType(node.path("basedOnSha"), JsonNodeType.STRING, "hymnEdit", dropped);
    noteWrongType(node.path("title"), JsonNodeType.STRING, "hymnEdit", dropped);
    Optional<String> basedOnSha = optionalText(node, "basedOnSha");
    Optional<String> title = optionalText(node, "title");
    if (!node.path("lyrics").isTextual() || (basedOnSha.isEmpty() && title.isEmpty())) {
      dropped.add("hymnEdit");
      return Optional.empty();
    }
    if (basedOnSha.isPresent() && title.isPresent()) {
      dropped.add("hymnEdit");
      title = Optional.empty();
    }
    return Optional.of(new LocalHymnEdit(text(node, "lyrics"), basedOnSha, title));
  }

  /**
   * The text entries of a list. Anything but a list, an object included, gives no entries (Changed
   * 2026-12-26, u4-service-builder code-generation, review-03: an object's text values were taken
   * as entries).
   */
  private static List<String> strings(JsonNode node, String key, Set<String> dropped) {
    List<String> strings = new ArrayList<>();
    if (!node.isArray()) {
      return strings;
    }
    for (JsonNode each : node) {
      if (each.isTextual()) {
        strings.add(each.asText());
      } else {
        dropped.add(key);
      }
    }
    return strings;
  }

  private static Map<String, String> names(JsonNode node, Set<String> dropped) {
    Map<String, String> names = new LinkedHashMap<>();
    if (node.isObject()) {
      node.properties()
          .forEach(
              entry -> {
                if (entry.getValue().isTextual()) {
                  names.put(entry.getKey(), entry.getValue().asText());
                } else {
                  dropped.add("names");
                }
              });
    }
    return names;
  }

  /**
   * Adds {@code key} to {@code dropped} when there is a value, it is not null and it is not of the
   * {@code expected} type. (Changed 2026-12-26, u4-service-builder code-generation, review-03.)
   */
  private static void noteWrongType(
      JsonNode value, JsonNodeType expected, String key, Set<String> dropped) {
    if (!value.isMissingNode() && !value.isNull() && value.getNodeType() != expected) {
      dropped.add(key);
    }
  }

  private static String text(JsonNode node, String key) {
    JsonNode value = node.path(key);
    return value.isTextual() ? value.asText() : "";
  }

  private static Optional<String> optionalText(JsonNode node, String key) {
    JsonNode value = node.path(key);
    return value.isTextual() ? Optional.of(value.asText()) : Optional.empty();
  }

  /** Every key of the object not in {@code known}, as plain Java values; a value may be null. */
  private static Map<String, Object> unknown(JsonNode node, Set<String> known) {
    Map<String, Object> unknown = new LinkedHashMap<>();
    if (node.isObject()) {
      node.properties()
          .forEach(
              entry -> {
                if (!known.contains(entry.getKey())) {
                  unknown.put(entry.getKey(), JSON.convertValue(entry.getValue(), Object.class));
                }
              });
    }
    return unknown;
  }

  // Writing.

  private static ObjectNode write(ServiceSnapshot service) {
    ObjectNode root = JSON.createObjectNode();
    root.put("serviceDate", service.serviceDate().serviceDate().toString());
    ArrayNode rows = root.putArray("rows");
    for (RowSnapshot row : service.rows()) {
      rows.add(write(row));
    }
    putAll(root, service.unknownKeys());
    return root;
  }

  private static ObjectNode write(RowSnapshot row) {
    ObjectNode node = JSON.createObjectNode();
    node.put("id", row.id().value());
    node.put("type", row.type());
    ObjectNode settings = node.putObject(SETTINGS);
    settings.put("title", row.title());
    settings.put("passage", row.passage());
    row.hymnId().ifPresent(id -> settings.put("hymnId", id));
    row.hymnCopy().ifPresent(copy -> settings.set("hymnCopy", write(copy)));
    row.hymnEdit().ifPresent(edit -> settings.set("hymnEdit", write(edit)));
    row.items().forEach(settings.putArray("items")::add);
    settings.put("text", row.text());
    settings.put("source", row.source());
    ObjectNode names = settings.putObject("names");
    row.names().forEach(names::put);
    settings.put("speaker", row.speaker());
    Map<String, Object> unknown = new LinkedHashMap<>(row.unknownKeys());
    Object unknownSettings = unknown.remove(SETTINGS);
    if (unknownSettings instanceof Map<?, ?> map) {
      map.forEach((key, value) -> settings.set(String.valueOf(key), JSON.valueToTree(value)));
    }
    putAll(node, unknown);
    return node;
  }

  private static ObjectNode write(HymnCopy copy) {
    ObjectNode node = JSON.createObjectNode();
    node.put("title", copy.title());
    ArrayNode blocks = node.putArray("blocks");
    for (HymnBlock block : copy.blocks()) {
      block.lines().forEach(blocks.addArray()::add);
    }
    return node;
  }

  /** (Added 2026-12-29, u5-hymns-and-sharing code-generation, Step 3.) */
  private static ObjectNode write(LocalHymnEdit edit) {
    ObjectNode node = JSON.createObjectNode();
    node.put("lyrics", edit.lyrics());
    edit.basedOnSha().ifPresent(sha -> node.put("basedOnSha", sha));
    edit.title().ifPresent(title -> node.put("title", title));
    return node;
  }

  private static void putAll(ObjectNode node, Map<String, Object> values) {
    values.forEach((key, value) -> node.set(key, JSON.valueToTree(value)));
  }
}
