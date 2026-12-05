package autoppt.core.model;

import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * One hymn of the shared library (contracts C5, C6). Owned by LibrarySync.
 *
 * @param arrangement the sung order of block names; empty means the blocks in file order
 * @param updated the date of the last save, when the file has one
 * @param updatedBy the typed user name of the last save, when the file has one
 * @param sha the version of the file in the shared library
 * @param extraFrontMatter every front-matter key this app does not know, as read and in file order,
 *     so a save writes it back unchanged (added 2026-12-05, review A-02). The map cannot be
 *     changed; a value may be null, as YAML allows
 */
public record Hymn(
    String hymnId,
    String title,
    String language,
    List<String> aliases,
    List<String> arrangement,
    List<HymnBlock> blocks,
    Optional<LocalDate> updated,
    Optional<String> updatedBy,
    String sha,
    Map<String, Object> extraFrontMatter) {
  public Hymn {
    Objects.requireNonNull(hymnId, "hymnId");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(language, "language");
    aliases = List.copyOf(aliases);
    arrangement = List.copyOf(arrangement);
    blocks = List.copyOf(blocks);
    Objects.requireNonNull(updated, "updated");
    Objects.requireNonNull(updatedBy, "updatedBy");
    Objects.requireNonNull(sha, "sha");
    extraFrontMatter = Collections.unmodifiableMap(new LinkedHashMap<>(extraFrontMatter));
  }

  /** A hymn whose front matter holds only keys this app knows. */
  public Hymn(
      String hymnId,
      String title,
      String language,
      List<String> aliases,
      List<String> arrangement,
      List<HymnBlock> blocks,
      Optional<LocalDate> updated,
      Optional<String> updatedBy,
      String sha) {
    this(hymnId, title, language, aliases, arrangement, blocks, updated, updatedBy, sha, Map.of());
  }
}
