package autoppt.library;

import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Writes one hymn file in the format {@link HymnFile} reads (contract C6; U5 security-design S5):
 * front matter between two {@code ---} lines, with the keys this app knows first and every other
 * key after them as it was read, then the blocks with one blank line between them. UTF-8 with no
 * byte-order mark, {@code \n} line ends only, one newline at the end. Added 2026-12-30,
 * u5-hymns-and-sharing code-generation, Step 10.
 */
public final class HymnFileWriter {

  private static final String FENCE = "---\n";

  /**
   * For writing only; reading goes through the safe mapper of {@code SafeParsing}. These two
   * settings must be on the mapper itself: the start marker is written before a single writer's
   * settings apply. The fences are this class's own, and a long value stays on its key's line.
   */
  private static final YAMLMapper YAML =
      YAMLMapper.builder()
          .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
          .disable(YAMLGenerator.Feature.SPLIT_LINES)
          .build();

  private HymnFileWriter() {}

  /**
   * The bytes of a hymn saved or added in the app.
   *
   * @param updated the date of this save
   * @param updatedBy the typed user name
   */
  public static byte[] write(Hymn hymn, LocalDate updated, String updatedBy) {
    ObjectNode front = known(hymn);
    front.put("updated", updated.toString());
    front.put("updatedBy", updatedBy);
    return bytes(front, hymn);
  }

  /** The bytes of a hymn file the migration proposes, which no one has saved yet (M7). */
  public static byte[] writeProposed(Hymn hymn) {
    return bytes(known(hymn), hymn);
  }

  private static ObjectNode known(Hymn hymn) {
    ObjectNode front = YAML.createObjectNode();
    front.put("schemaVersion", HymnFile.KNOWN_VERSION);
    front.put("id", hymn.hymnId());
    front.put("title", hymn.title());
    front.put("language", hymn.language());
    if (!hymn.aliases().isEmpty()) {
      hymn.aliases().forEach(front.putArray("aliases")::add);
    }
    return front;
  }

  private static byte[] bytes(ObjectNode front, Hymn hymn) {
    for (Map.Entry<String, Object> unknown : hymn.extraFrontMatter().entrySet()) {
      front.set(unknown.getKey(), YAML.valueToTree(unknown.getValue()));
    }
    String body =
        hymn.blocks().stream()
            .map(HymnBlock::lines)
            .map(lines -> String.join("\n", lines))
            .collect(Collectors.joining("\n\n"));
    String file = FENCE + yaml(front) + FENCE + body + "\n";
    // A carriage return left inside a pasted line is a line end too.
    return file.replace("\r\n", "\n").replace('\r', '\n').getBytes(StandardCharsets.UTF_8);
  }

  private static String yaml(ObjectNode front) {
    try {
      return YAML.writeValueAsString(front);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot write the hymn's front matter", e);
    }
  }
}
