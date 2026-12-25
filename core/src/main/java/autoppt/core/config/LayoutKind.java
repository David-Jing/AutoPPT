package autoppt.core.config;

import java.util.Optional;

/**
 * The layout kinds of slide-types.yaml (contract C7). {@link SlideType#layoutKind()} stays the
 * string as written; {@link #of(String)} maps it to a kind, and a string that is none of them is
 * reported by {@link SettingsCheck}. The sermon kind is the Sermon Header slide, then the passage
 * slides when its passage field is not empty (Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 3).
 */
public enum LayoutKind {
  PASSAGE("passage"),
  REFERENCE_PASSAGE("reference-passage"),
  HYMN("hymn"),
  TEXT_BLOCKS("text-blocks"),
  QUOTE("quote"),
  HEADER("header"),
  STATIC("static"),
  SCHEDULE("schedule"),
  TITLE_ONLY("title-only"),
  SERMON("sermon");

  private final String written;

  LayoutKind(String written) {
    this.written = written;
  }

  /** The kind written exactly so in slide-types.yaml, or nothing when no kind is. */
  public static Optional<LayoutKind> of(String written) {
    for (LayoutKind kind : values()) {
      if (kind.written.equals(written)) {
        return Optional.of(kind);
      }
    }
    return Optional.empty();
  }
}
