package autoppt.core.layout;

import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutSettings;
import autoppt.core.layout.LayoutException.Reason;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Placeholder;
import autoppt.core.model.TemplateSlide;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * The title rules (BR6.1, BR6.2). A title is written in capitals, converted with {@code
 * Locale.ROOT} so the computer's language never changes it. It is then measured against the slide's
 * {Title} box by width only (Q1 C): the box width less {@code sideInset} on each side, with
 * measured widths multiplied by the font's {@code widthScale}; no box height is used. It is written
 * on one line at the template size when it fits there, else on 2 lines at the small size, else on 2
 * lines at that size, cut at the last whole word that fits, with "…". The small size is the {Title}
 * box's own template size times the slide type's {@code titleSmallScale}, rounded down to a whole
 * point (U3 Q13). The Sermon Header's title is never measured: template size, as many lines as it
 * needs (Q35 A). Its caller knows it by its editor and asks for {@link #unmeasured(String)} (Q12 A;
 * Changed 2026-12-25, u4-service-builder code-generation, Step 2: it was known here by its tag).
 */
final class Titles {

  private static final String TITLE = "{Title}";
  private static final String ELLIPSIS = SlideText.ELLIPSIS;

  /**
   * A title as written: the text, and the small size when it is on 2 lines.
   *
   * @param size empty for a title at the template size
   */
  record Title(String text, OptionalDouble size) {}

  private final TextMeasurer measurer;
  private final LayoutSettings settings;
  private final FontMap fonts;

  Titles(TextMeasurer measurer, LayoutSettings settings, FontMap fonts) {
    this.measurer = measurer;
    this.settings = settings;
    this.fonts = fonts;
  }

  /**
   * The title for a slide made from {@code slide}.
   *
   * @throws LayoutException when the title must be measured and the {Title} box, its font or a
   *     setting it needs is missing
   */
  Title fit(String typed, OptionalDouble smallScale, TemplateSlide slide) throws LayoutException {
    return fit(typed, "", smallScale, slide);
  }

  /**
   * As {@link #fit(String, OptionalDouble, TemplateSlide)}, measuring the title with {@code
   * counter} after it (a hymn's " (9/9)", BR4.5). The counter is not part of the returned text: the
   * caller writes the real one after it, so a cut title reads "LONG TITLE… (2/5)" (Q45).
   */
  Title fit(String typed, String counter, OptionalDouble smallScale, TemplateSlide slide)
      throws LayoutException {
    String text = capitals(typed);
    if (text.isEmpty()) {
      return new Title(text, OptionalDouble.empty());
    }
    Placeholder placeholder =
        slide
            .placeholder(TITLE)
            .orElseThrow(() -> cannotMeasure(Reason.TITLE_PLACEHOLDER_MISSING, ""));
    BoxSize box =
        placeholder
            .box()
            .orElseThrow(() -> cannotMeasure(Reason.BOX_SIZE_MISSING, "placeholder=" + TITLE));
    String family = measurementFamily(placeholder);
    double width = width(placeholder, box);

    if (lines(family, text + counter, box.fontSizePt(), width) == 1) {
      return new Title(text, OptionalDouble.empty());
    }
    double small = smallSize(box, smallScale);
    if (lines(family, text + counter, small, width) <= 2) {
      return new Title(text, OptionalDouble.of(small));
    }
    return new Title(cut(family, text, counter, small, width), OptionalDouble.of(small));
  }

  /** A title that is never measured (the Sermon Header's): in capitals, at the template size. */
  Title unmeasured(String typed) {
    return new Title(capitals(typed), OptionalDouble.empty());
  }

  private static String capitals(String typed) {
    return typed.strip().toUpperCase(Locale.ROOT);
  }

  /**
   * The longest start of the title, ending at a whole word, that fits on 2 lines with "…" after it;
   * when not even the first word does, the longest start of that word that does.
   */
  private String cut(String family, String text, String counter, double size, double width) {
    List<String> words = List.of(text.split(" +"));
    for (int count = words.size() - 1; count >= 1; count--) {
      String candidate = String.join(" ", words.subList(0, count)) + ELLIPSIS;
      if (lines(family, candidate + counter, size, width) <= 2) {
        return candidate;
      }
    }
    String word = words.getFirst();
    for (int end = word.offsetByCodePoints(word.length(), -1);
        end > 0;
        end = word.offsetByCodePoints(end, -1)) {
      String candidate = word.substring(0, end) + ELLIPSIS;
      if (lines(family, candidate + counter, size, width) <= 2) {
        return candidate;
      }
    }
    return ELLIPSIS;
  }

  /**
   * The box's template size times the scale, rounded down to a whole point (Q13). The tiny amount
   * added before rounding keeps a product such as 0.29 times 100 from landing just below 29.
   */
  private static double smallSize(BoxSize box, OptionalDouble smallScale) throws LayoutException {
    double scale =
        smallScale.orElseThrow(
            () -> cannotMeasure(Reason.BOX_SIZE_MISSING, "missing=titleSmallScale"));
    double small = Math.floor(box.fontSizePt() * scale + 1e-9);
    if (small < 1) {
      throw cannotMeasure(
          Reason.BOX_TOO_SMALL, "placeholder=" + TITLE + " titleSmallScale=" + scale);
    }
    return small;
  }

  private int lines(String family, String text, double size, double width) {
    return measurer.wrapLines(family, text, size, width).size();
  }

  /** The unscaled width a title line may take: the box less both side insets, over widthScale. */
  private double width(Placeholder placeholder, BoxSize box) throws LayoutException {
    String key = fontKey(placeholder);
    double sideInset =
        settings
            .sideInset()
            .orElseThrow(() -> cannotMeasure(Reason.BOX_SIZE_MISSING, "missing=sideInset"));
    double widthScale =
        fonts
            .metrics(key)
            .widthScale()
            .orElseThrow(
                () ->
                    cannotMeasure(
                        Reason.FONT_FAMILY_UNKNOWN, "family=" + key + " missing=widthScale"));
    double width = (box.widthPt() - 2 * sideInset) / widthScale;
    if (width <= 0) {
      throw cannotMeasure(Reason.BOX_TOO_SMALL, "placeholder=" + TITLE);
    }
    return width;
  }

  /** The placeholder's fonts.yaml key: its family, or "family Bold" when the text is bold. */
  private static String fontKey(Placeholder placeholder) throws LayoutException {
    Optional<String> family = placeholder.fontFamily();
    if (family.isEmpty()) {
      throw cannotMeasure(Reason.FONT_FAMILY_MISSING, "placeholder=" + TITLE);
    }
    return placeholder.bold() ? family.get() + " Bold" : family.get();
  }

  private String measurementFamily(Placeholder placeholder) throws LayoutException {
    String key = fontKey(placeholder);
    String measurement =
        fonts
            .measurementFont(key)
            .orElseThrow(() -> cannotMeasure(Reason.FONT_FAMILY_UNKNOWN, "family=" + key));
    if (!measurer.supports(measurement)) {
      throw cannotMeasure(
          Reason.MEASUREMENT_FONT_MISSING, "family=" + key + " measurementFont=" + measurement);
    }
    return measurement;
  }

  private static LayoutException cannotMeasure(Reason reason, String detail) {
    return new LayoutException(reason, detail);
  }
}
