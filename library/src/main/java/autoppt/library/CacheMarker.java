package autoppt.library;

import autoppt.core.config.SafeParsing;
import autoppt.core.config.SchemaVersionReader;
import autoppt.core.ports.PortFailure;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The cache marker {@code library/complete.json} (functional-spec R8, the data table): the commit
 * and tree the cache was built from, when it was written, the number of hymns and configuration
 * files, and the SHA of each stored file, which a refresh compares with the listing. The cache is
 * complete only while this file exists. It is a local file this app alone writes.
 *
 * @param files the SHA of each stored file, by library path
 */
record CacheMarker(String commitSha, String treeSha, Instant writtenAt, Map<String, String> files) {

  /** The marker's schema version. */
  static final int VERSION = 1;

  CacheMarker {
    Objects.requireNonNull(commitSha, "commitSha");
    Objects.requireNonNull(treeSha, "treeSha");
    Objects.requireNonNull(writtenAt, "writtenAt");
    files = Collections.unmodifiableMap(new TreeMap<>(files));
  }

  long hymnCount() {
    return files.keySet().stream().filter(LibraryPaths::isHymn).count();
  }

  long configCount() {
    return files.size() - hymnCount();
  }

  byte[] toJson() {
    ObjectNode root = SafeParsing.json().createObjectNode();
    root.put("schemaVersion", VERSION);
    root.put("commitSha", commitSha);
    root.put("treeSha", treeSha);
    root.put("writtenAt", writtenAt.toString());
    root.put("hymnCount", hymnCount());
    root.put("configCount", configCount());
    ObjectNode index = root.putObject("files");
    files.forEach(index::put);
    try {
      return SafeParsing.json()
          .writerWithDefaultPrettyPrinter()
          .writeValueAsString(root)
          .getBytes(StandardCharsets.UTF_8);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("the marker is always writable", e);
    }
  }

  /**
   * The marker in the text, or empty when it cannot be read; a marker that is not read means no
   * complete cache.
   */
  static Optional<CacheMarker> parse(String text) {
    try {
      JsonNode root = new SchemaVersionReader().readJson(text, VERSION);
      Map<String, String> files = new TreeMap<>();
      for (Map.Entry<String, JsonNode> entry : root.path("files").properties()) {
        String sha = entry.getValue().asText();
        if (!LibraryPaths.isKept(entry.getKey()) || !LibraryPaths.isSha(sha)) {
          return Optional.empty();
        }
        files.put(entry.getKey(), sha);
      }
      return Optional.of(
          new CacheMarker(
              root.path("commitSha").asText(),
              root.path("treeSha").asText(),
              Instant.parse(root.path("writtenAt").asText()),
              files));
    } catch (PortFailure | RuntimeException e) {
      return Optional.empty();
    }
  }
}
