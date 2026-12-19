package autoppt.core.model;

import java.util.Objects;

/** The styles a {@link StyledRange} can carry (contract C5; FR5.8, FR5.9, FR9.1, FR9.6). */
public sealed interface Style {

  /** Bold text. */
  record Bold() implements Style {}

  /** Italic text. */
  record Italic() implements Style {}

  /** Superscript text, used for verse numbers. */
  record Superscript() implements Style {}

  /** A hanging indent, in points. */
  record HangingIndent(double start, double firstLine) implements Style {}

  /**
   * A paragraph aligned to the end, used for the reference line, kept {@code indentEnd} points from
   * the right edge (changed 2026-12-05: indentEnd rather than trailing spaces, which Slides may
   * trim).
   */
  record AlignEnd(double indentEnd) implements Style {
    /** Flush with the end. */
    public AlignEnd() {
      this(0);
    }
  }

  /**
   * The space above a paragraph, in points: the verse gap the layout measured (added 2026-12-05,
   * manual test).
   */
  record SpaceAbove(double points) implements Style {
    public SpaceAbove {
      if (!(points >= 0) || Double.isInfinite(points)) {
        throw new IllegalArgumentException("space above must not be negative");
      }
    }
  }

  /** A link. */
  record Link(String url) implements Style {
    public Link {
      Objects.requireNonNull(url, "url");
    }
  }

  /**
   * A Google bullet on a paragraph whose text starts with one tab per nesting level (U3 Q9 A).
   * Numbered lists are plain-text numbers with a {@link HangingIndent}, so there is no numbered
   * style.
   *
   * @param level the nesting level, from 0
   * @param indentStart the indent of the paragraph's text, in points
   * @param indentFirstLine the indent of the bullet glyph, in points
   */
  record BulletList(int level, double indentStart, double indentFirstLine) implements Style {
    public BulletList {
      if (level < 0) {
        throw new IllegalArgumentException("a bullet level must not be negative");
      }
    }
  }
}
