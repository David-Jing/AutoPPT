package autoppt.library;

import autoppt.core.config.SafeParsing;
import autoppt.core.config.SchemaVersionReader;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one hymn file (contract C6): front matter between two {@code ---} lines, then blocks that
 * each start with a header line such as {@code [v1]}. Read as UTF-8 with a byte-order mark and CRLF
 * line ends tolerated. A higher {@code schemaVersion} than this app knows is {@code
 * NeedsAppUpdate}; anything else that cannot be read is {@code Malformed}. Front-matter keys this
 * app does not know are kept, in file order, on {@link Hymn#extraFrontMatter()} (review A-02).
 */
final class HymnFile {

  /** The hymn schema version this app knows. */
  static final int KNOWN_VERSION = 1;

  private static final Set<String> KNOWN_KEYS =
      Set.of(
          "schemaVersion",
          "id",
          "title",
          "language",
          "aliases",
          "arrangement",
          "updated",
          "updatedBy");

  private static final Pattern HEADER = Pattern.compile("\\[([^\\[\\]]+)\\]\\s*");
  private static final String FENCE = "---";

  private HymnFile() {}

  /**
   * Parses the file at the library path {@code hymns/<id>.md}.
   *
   * @param sha the file's version in the shared library
   */
  static Hymn parse(String path, byte[] bytes, String sha) throws PortFailure {
    if (bytes.length > SafeParsing.MAX_BYTES) {
      throw malformed("HYMN_TOO_LARGE");
    }
    List<String> lines = lines(decode(bytes));
    int close = closingFence(lines);
    if (close < 0) {
      throw malformed("HYMN_NO_FRONT_MATTER");
    }
    JsonNode front =
        new SchemaVersionReader()
            .readYaml(String.join("\n", lines.subList(1, close)), KNOWN_VERSION);
    String id = text(front, "id");
    if (!path.equals("hymns/" + id + ".md")) {
      throw malformed("HYMN_ID_NOT_FILE_NAME");
    }
    return new Hymn(
        id,
        text(front, "title"),
        text(front, "language"),
        texts(front, "aliases"),
        texts(front, "arrangement"),
        blocks(lines.subList(close + 1, lines.size())),
        date(front, "updated"),
        optionalText(front, "updatedBy"),
        sha,
        extra(front));
  }

  /** The front matter's YAML text, when the text has one. */
  static Optional<String> frontMatter(String text) {
    List<String> lines = lines(text);
    int close = closingFence(lines);
    return close < 0 ? Optional.empty() : Optional.of(String.join("\n", lines.subList(1, close)));
  }

  private static List<String> lines(String text) {
    String normal = text.replace("\r\n", "\n");
    if (normal.startsWith("\uFEFF")) {
      normal = normal.substring(1);
    }
    return List.of(normal.split("\n", -1));
  }

  /** The index of the line that closes the front matter, or -1 when there is none. */
  private static int closingFence(List<String> lines) {
    if (lines.isEmpty() || !lines.get(0).strip().equals(FENCE)) {
      return -1;
    }
    for (int i = 1; i < lines.size(); i++) {
      if (lines.get(i).strip().equals(FENCE)) {
        return i;
      }
    }
    return -1;
  }

  private static String decode(byte[] bytes) throws PortFailure {
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(bytes))
          .toString();
    } catch (CharacterCodingException e) {
      throw malformed("HYMN_NOT_UTF8");
    }
  }

  private static List<HymnBlock> blocks(List<String> body) throws PortFailure {
    List<HymnBlock> blocks = new ArrayList<>();
    String header = null;
    List<String> blockLines = new ArrayList<>();
    for (String line : body) {
      Matcher matcher = HEADER.matcher(line.strip());
      if (matcher.matches()) {
        if (header != null) {
          blocks.add(new HymnBlock(header, trimBlank(blockLines)));
        }
        header = line.strip();
        blockLines = new ArrayList<>();
      } else if (header == null) {
        if (!line.isBlank()) {
          throw malformed("HYMN_TEXT_BEFORE_BLOCK");
        }
      } else {
        blockLines.add(line.stripTrailing());
      }
    }
    if (header != null) {
      blocks.add(new HymnBlock(header, trimBlank(blockLines)));
    }
    if (blocks.isEmpty()) {
      throw malformed("HYMN_NO_BLOCKS");
    }
    return blocks;
  }

  private static List<String> trimBlank(List<String> lines) {
    int start = 0;
    int end = lines.size();
    while (start < end && lines.get(start).isBlank()) {
      start++;
    }
    while (end > start && lines.get(end - 1).isBlank()) {
      end--;
    }
    return lines.subList(start, end);
  }

  private static Map<String, Object> extra(JsonNode front) {
    Map<String, Object> extra = new LinkedHashMap<>();
    for (Map.Entry<String, JsonNode> field : front.properties()) {
      if (!KNOWN_KEYS.contains(field.getKey())) {
        JsonNode value = field.getValue();
        extra.put(
            field.getKey(),
            value.isNull() ? null : SafeParsing.yaml().convertValue(value, Object.class));
      }
    }
    return extra;
  }

  private static String text(JsonNode front, String field) throws PortFailure {
    return optionalText(front, field).orElseThrow(() -> malformed("HYMN_MISSING_" + field));
  }

  private static Optional<String> optionalText(JsonNode front, String field) throws PortFailure {
    JsonNode node = front.get(field);
    if (node == null || node.isNull()) {
      return Optional.empty();
    }
    if (!node.isValueNode() || node.asText().isBlank()) {
      throw malformed("HYMN_BAD_" + field);
    }
    return Optional.of(node.asText());
  }

  private static List<String> texts(JsonNode front, String field) throws PortFailure {
    JsonNode node = front.get(field);
    if (node == null || node.isNull()) {
      return List.of();
    }
    if (!node.isArray()) {
      throw malformed("HYMN_BAD_" + field);
    }
    List<String> values = new ArrayList<>();
    for (JsonNode item : node) {
      if (!item.isValueNode() || item.isNull()) {
        throw malformed("HYMN_BAD_" + field);
      }
      values.add(item.asText());
    }
    return values;
  }

  private static Optional<LocalDate> date(JsonNode front, String field) throws PortFailure {
    Optional<String> value = optionalText(front, field);
    if (value.isEmpty()) {
      return Optional.empty();
    }
    try {
      return Optional.of(LocalDate.parse(value.get()));
    } catch (DateTimeParseException e) {
      throw malformed("HYMN_BAD_" + field);
    }
  }

  private static PortFailure malformed(String code) {
    return new PortFailure(Kind.Malformed, code.toUpperCase(Locale.ROOT));
  }
}
