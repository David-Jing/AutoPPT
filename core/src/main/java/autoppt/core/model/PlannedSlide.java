package autoppt.core.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * One slide to write (contract C4, a closed shape owned by U2).
 *
 * @param templateTag the tag of the template slide to duplicate, for example "autoppt:title-text 2"
 * @param backgroundIndex set only when templateTag is "autoppt:hymn-background"
 * @param replacements placeholder name to text, for example "{Text}"
 * @param styledRanges the styles over the replacement text
 * @param notes speaker notes; empty except the Chinese reminder
 */
public record PlannedSlide(
    String templateTag,
    OptionalInt backgroundIndex,
    Map<String, String> replacements,
    List<StyledRange> styledRanges,
    String notes) {
  public PlannedSlide {
    Objects.requireNonNull(templateTag, "templateTag");
    Objects.requireNonNull(backgroundIndex, "backgroundIndex");
    replacements = Map.copyOf(replacements);
    styledRanges = List.copyOf(styledRanges);
    Objects.requireNonNull(notes, "notes");
  }
}
