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

  /** A paragraph aligned to the end, used for the reference line. */
  record AlignEnd() implements Style {}

  /** A link. */
  record Link(String url) implements Style {
    public Link {
      Objects.requireNonNull(url, "url");
    }
  }

  /** A bullet list. */
  record BulletList() implements Style {}

  /** A numbered list. */
  record NumberedList() implements Style {}
}
