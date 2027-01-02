package autoppt.core.config;

import java.util.Objects;
import java.util.Optional;

/**
 * The values of layout.yaml, in points unless said otherwise. Every value is optional when read and
 * has no fallback: an absent value is empty here, and {@link SettingsCheck} reports it at Make
 * slides for the slide types that need it. layout.yaml's {@code sourceIndent} is not read. There is
 * no small title size here: each slide type has its {@code titleSmallScale}.
 *
 * @param verseGap the space above each verse after the first and above the reference line, where
 *     the reference has no blank line before it
 * @param blockGap the space between hymn blocks that share a slide
 * @param paragraphGap the space between text paragraphs and list items, and above a quote's source
 * @param safetyMargin taken off the box height. The Slides API does not expose a text box's insets,
 *     so this must cover the box's top and bottom inset plus any measurement error
 * @param sideInset taken off each side of the box width, for the text box's inner padding
 * @param referenceRightIndent the end indent of the passage reference line and the quote's source
 *     line, written as its paragraph's indentEnd and taken off its wrap width
 * @param verseTextStart the distance from the inside of the box padding to each verse's first word
 * @param verseNumberScale the width of a raised verse number as a fraction of its width at the body
 *     size, because Slides draws a superscript smaller; above 0 and at most 1
 * @param verseNumberGap the number of spaces between a verse number and the verse's first word,
 *     when every verse number in the row has 1 or 2 digits
 * @param wideVerseNumberGap the number of spaces there when any verse number in the row has 3
 *     digits
 * @param hymnSplitFrom the start of the range, as a fraction of a lyric line's length, where a line
 *     too wide is split at punctuation; 0 to 1
 * @param hymnSplitTo the end of that range; 0 to 1, and not below {@code hymnSplitFrom}
 * @param emptyRoleText the text of an empty schedule role
 * @param titleSplit where a title that would fit one line at the small size is broken into 2: the
 *     first space whose top line is at least this fraction of the title's width; above 0 and below
 *     1
 */
public record LayoutSettings(
    Optional<Double> verseGap,
    Optional<Double> blockGap,
    Optional<Double> paragraphGap,
    Optional<Double> safetyMargin,
    Optional<Double> sideInset,
    Optional<Double> referenceRightIndent,
    Optional<Double> verseTextStart,
    Optional<Double> verseNumberScale,
    Optional<Double> verseNumberGap,
    Optional<Double> wideVerseNumberGap,
    Optional<Double> hymnSplitFrom,
    Optional<Double> hymnSplitTo,
    Optional<String> emptyRoleText,
    Optional<Double> titleSplit) {

  public LayoutSettings {
    atLeast(verseGap, 0, "verseGap");
    atLeast(blockGap, 0, "blockGap");
    atLeast(paragraphGap, 0, "paragraphGap");
    atLeast(safetyMargin, 0, "safetyMargin");
    atLeast(sideInset, 0, "sideInset");
    atLeast(referenceRightIndent, 0, "referenceRightIndent");
    atLeast(verseTextStart, 0, "verseTextStart");
    Objects.requireNonNull(verseNumberScale, "verseNumberScale");
    if (verseNumberScale.isPresent()
        && !(verseNumberScale.get() > 0 && verseNumberScale.get() <= 1)) {
      throw new IllegalArgumentException("verseNumberScale must be above 0 and at most 1");
    }
    atLeast(verseNumberGap, 0, "verseNumberGap");
    atLeast(wideVerseNumberGap, 0, "wideVerseNumberGap");
    fraction(hymnSplitFrom, "hymnSplitFrom");
    fraction(hymnSplitTo, "hymnSplitTo");
    if (hymnSplitFrom.isPresent()
        && hymnSplitTo.isPresent()
        && hymnSplitFrom.get() > hymnSplitTo.get()) {
      throw new IllegalArgumentException("hymnSplitFrom must not be above hymnSplitTo");
    }
    Objects.requireNonNull(emptyRoleText, "emptyRoleText");
    Objects.requireNonNull(titleSplit, "titleSplit");
    if (titleSplit.isPresent() && !(titleSplit.get() > 0 && titleSplit.get() < 1)) {
      throw new IllegalArgumentException("titleSplit must be above 0 and below 1");
    }
  }

  private static void atLeast(Optional<Double> value, double least, String name) {
    Objects.requireNonNull(value, name);
    if (value.isPresent() && !(value.get() >= least)) {
      throw new IllegalArgumentException(name + " must be at least " + least);
    }
  }

  private static void fraction(Optional<Double> value, String name) {
    atLeast(value, 0, name);
    if (value.isPresent() && value.get() > 1) {
      throw new IllegalArgumentException(name + " must be at most 1");
    }
  }
}
