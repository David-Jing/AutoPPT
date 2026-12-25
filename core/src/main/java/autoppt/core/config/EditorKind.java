package autoppt.core.config;

import java.util.Optional;

/**
 * The editors of slide-types.yaml (contract C7): which editor the app shows for a type. {@link
 * SlideType#editor()} stays the string as written; {@link #of(String)} maps it to a kind. Added
 * 2026-12-25, u4-service-builder code-generation, Step 2. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 3: sermon takes the place of sermon-header.
 */
public enum EditorKind {
  PASSAGE("passage"),
  REFERENCE_PASSAGE("reference-passage"),
  HYMN("hymn"),
  TEXT_BLOCKS("text-blocks"),
  CATECHISM("catechism"),
  QUOTE("quote"),
  SCHEDULE("schedule"),
  HEADER("header"),
  SERMON("sermon"),
  TITLE_ONLY("title-only"),
  STATIC("static");

  private final String written;

  EditorKind(String written) {
    this.written = written;
  }

  /** The editor written exactly so in slide-types.yaml, or nothing when no editor is. */
  public static Optional<EditorKind> of(String written) {
    for (EditorKind kind : values()) {
      if (kind.written.equals(written)) {
        return Optional.of(kind);
      }
    }
    return Optional.empty();
  }
}
