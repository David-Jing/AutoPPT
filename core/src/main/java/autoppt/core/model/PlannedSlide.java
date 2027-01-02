package autoppt.core.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * One slide to write.
 *
 * @param templateTag the tag of the template slide to duplicate, for example "autoppt:title-text 2"
 * @param backgroundIndex set only when templateTag is "autoppt:hymn-background"
 * @param replacements placeholder name to text, for example "{Text}"; a title may hold U+000B, a
 *     line break within its paragraph
 * @param styledRanges the styles over the replacement text
 * @param notes speaker notes; empty except the Chinese reminder
 * @param titleSize the small title size in points, set only on a title that does not fit one line
 *     at the template size
 * @param textBoxTopShift points the top of {Text} moves down, its bottom staying put; set only on a
 *     hymn slide with a 2-line title, 0 elsewhere
 */
public record PlannedSlide(
    String templateTag,
    OptionalInt backgroundIndex,
    Map<String, String> replacements,
    List<StyledRange> styledRanges,
    String notes,
    OptionalDouble titleSize,
    double textBoxTopShift) {
  public PlannedSlide {
    Objects.requireNonNull(templateTag, "templateTag");
    Objects.requireNonNull(backgroundIndex, "backgroundIndex");
    replacements = Map.copyOf(replacements);
    styledRanges = List.copyOf(styledRanges);
    Objects.requireNonNull(notes, "notes");
    Objects.requireNonNull(titleSize, "titleSize");
    if (!(textBoxTopShift >= 0) || Double.isInfinite(textBoxTopShift)) {
      throw new IllegalArgumentException("the text box top shift must not be negative");
    }
  }
}
