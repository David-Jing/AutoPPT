package autoppt.core.model;

import java.util.Objects;
import java.util.Optional;

/**
 * One placeholder in a template slide, such as {@code {Text}}, with the style its text has once the
 * template's inheritance is applied (the template reader resolves it).
 *
 * @param name the placeholder as written, for example "{Text}"
 * @param box the box width, height and font size; empty when the template does not say
 * @param fontFamily the font of the placeholder's text; empty when the template does not say
 * @param bold whether the placeholder's text is bold; false when the template does not say
 * @param lineSpacingPercent the paragraph line spacing in percent, as the Slides {@code
 *     ParagraphStyle.lineSpacing} gives it (100 is single spacing); {@link #SINGLE_SPACING} when
 *     the template does not say (added 2026-12-05, manual test)
 * @param anchor where the box anchors its text vertically; empty when the template does not say
 */
public record Placeholder(
    String name,
    Optional<BoxSize> box,
    Optional<String> fontFamily,
    boolean bold,
    double lineSpacingPercent,
    Optional<Anchor> anchor) {

  /** Single line spacing, in percent. */
  public static final double SINGLE_SPACING = 100;

  public Placeholder {
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(box, "box");
    Objects.requireNonNull(fontFamily, "fontFamily");
    Objects.requireNonNull(anchor, "anchor");
    if (!(lineSpacingPercent > 0) || Double.isInfinite(lineSpacingPercent)) {
      throw new IllegalArgumentException("line spacing must be positive");
    }
  }

  /** A placeholder whose template gives no anchoring. */
  public Placeholder(
      String name,
      Optional<BoxSize> box,
      Optional<String> fontFamily,
      boolean bold,
      double lineSpacingPercent) {
    this(name, box, fontFamily, bold, lineSpacingPercent, Optional.empty());
  }

  /** A placeholder with single line spacing. */
  public Placeholder(
      String name, Optional<BoxSize> box, Optional<String> fontFamily, boolean bold) {
    this(name, box, fontFamily, bold, SINGLE_SPACING);
  }

  /** A placeholder whose text is not bold, with single line spacing. */
  public Placeholder(String name, Optional<BoxSize> box, Optional<String> fontFamily) {
    this(name, box, fontFamily, false);
  }
}
