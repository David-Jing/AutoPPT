package autoppt.core.layout;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutSettings;
import autoppt.core.layout.LayoutException.Reason;
import autoppt.core.layout.Paginator.Block;
import autoppt.core.layout.Paginator.Page;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Passage;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import autoppt.core.model.Verse;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * The thin passage layout of rule R20. The {Text} box's width, height and font size come from the
 * template; text is measured with the measurement font fonts.yaml names and wrapped at the box
 * width less layout.yaml's side inset on each side, with measured widths multiplied by the font's
 * fonts.yaml {@code widthScale}. A line is the font's fonts.yaml {@code lineHeight} times the font
 * size, times the placeholder's paragraph line spacing (changed 2026-12-05, manual test and
 * calibration; since U3 a missing layout or font value cannot be measured and is never replaced by
 * a built-in one, BR8.1). Each verse is one paragraph (its number in superscript, a space, the text
 * with line breaks removed); paragraphs are separated by the verse gap, which is also written as
 * each later paragraph's space above, so the slide shows what was measured (changed 2026-12-05).
 * Each piece starts a new slide, and so does the first verse of a new chapter within a piece
 * (David's rule, changed 2026-12-05). Each chapter's own reference ({@link ChapterReferences}) is
 * the last paragraph of its last slide, aligned to the end, kept layout.yaml's referenceRightIndent
 * from the right edge and measured at that narrower width (changed 2026-12-05). Bold text is
 * measured with fonts.yaml's "family Bold" entry. When the slide cannot be measured, the {@link
 * LayoutException} carries a {@link LayoutException.Reason} code and template facts for the log;
 * the row shows only the plain message. U3 completes it.
 */
public final class PassageLayout {

  /** The placeholder the passage goes into. */
  public static final String TEXT = "{Text}";

  private static final String DASH = "\u2014";

  private final TextMeasurer measurer;
  private final LayoutSettings settings;
  private final FontMap fonts;

  /** A layout that measures with {@code measurer}, using the layout values and the font map. */
  public PassageLayout(TextMeasurer measurer, LayoutSettings settings, FontMap fonts) {
    this.measurer = measurer;
    this.settings = settings;
    this.fonts = fonts;
  }

  /** One paragraph, its wrapped lines, and how to style it. */
  private record Paragraph(
      String text, int numberLength, boolean reference, List<TextMeasurer.Line> lines) {}

  /** The box to fill, already measured; {@code wrapWidth} is the width less both side insets. */
  private record Box(
      String family,
      BoxSize size,
      double wrapWidth,
      double referenceWidth,
      Paginator paginator,
      double verseGap,
      double referenceRightIndent) {}

  /**
   * The row's slides, one or more for each piece.
   *
   * @throws LayoutException with the plain reason when the slide cannot be measured
   */
  public PlannedRow layout(RowId row, String tag, List<Passage> pieces, TemplateInfo template)
      throws LayoutException {
    Box box = measure(tag, template);
    List<PlannedSlide> slides = new ArrayList<>();
    for (Passage piece : pieces) {
      // How many lines of each paragraph earlier pages used, to rebuild split parts.
      Map<Paragraph, Integer> usedLines = new IdentityHashMap<>();
      List<List<Block>> chapters = chapters(piece, box);
      for (List<Block> chapter : chapters) {
        for (Page page : box.paginator().paginate(chapter)) {
          slides.add(slide(tag, page, usedLines, box));
        }
      }
    }
    return new PlannedRow(row, slides);
  }

  private Box measure(String tag, TemplateInfo template) throws LayoutException {
    TemplateSlide slide =
        template
            .slideWithTag(tag)
            .orElseThrow(() -> cannotMeasure(Reason.TAG_MISSING, "tag=" + tag));
    Placeholder text =
        slide.placeholder(TEXT).orElseThrow(() -> cannotMeasure(Reason.TEXT_PLACEHOLDER_MISSING));
    BoxSize size = text.box().orElseThrow(() -> cannotMeasure(Reason.BOX_SIZE_MISSING));
    String key = fontKey(text);
    String family = measurementFamily(key);
    FontMetrics metrics = fonts.metrics(key);
    // No value has a fallback (BR8.1): a missing one cannot be measured. The settings check
    // reports it before a run gets here; this keeps the layout from guessing if it did not.
    double lineHeight = fontValue(metrics.lineHeight(), key, "lineHeight");
    double widthScale = fontValue(metrics.widthScale(), key, "widthScale");
    double verseGap = layoutValue(settings.verseGap(), "verseGap");
    double safetyMargin = layoutValue(settings.safetyMargin(), "safetyMargin");
    double sideInset = layoutValue(settings.sideInset(), "sideInset");
    double referenceRightIndent =
        layoutValue(settings.referenceRightIndent(), "referenceRightIndent");
    double spacing = text.lineSpacingPercent();
    double single = lineHeight * size.fontSizePt();
    double line = single * spacing / 100;
    double capacity = size.heightPt() - safetyMargin;
    // Measured widths times the width scale fit the box when the unscaled ones fit this width.
    double wrapWidth = (size.widthPt() - 2 * sideInset) / widthScale;
    if (capacity < line || wrapWidth <= 0) {
      throw cannotMeasure(
          Reason.BOX_TOO_SMALL,
          String.format(
              Locale.ROOT,
              "widthPt=%.1f heightPt=%.1f fontSizePt=%.1f lineHeightPt=%.1f"
                  + " lineSpacingPercent=%.1f widthScale=%.2f safetyMarginPt=%.1f sideInsetPt=%.1f",
              size.widthPt(),
              size.heightPt(),
              size.fontSizePt(),
              line,
              spacing,
              widthScale,
              safetyMargin,
              sideInset));
    }
    double referenceWidth = wrapWidth - referenceRightIndent / widthScale;
    return new Box(
        family,
        size,
        wrapWidth,
        referenceWidth,
        new Paginator(line, verseGap, capacity),
        verseGap,
        referenceRightIndent);
  }

  /** A fonts.yaml value of the font, or the cannot-measure failure naming what is missing. */
  private static double fontValue(Optional<Double> value, String key, String name)
      throws LayoutException {
    return value.orElseThrow(
        () -> cannotMeasure(Reason.FONT_FAMILY_UNKNOWN, "family=" + key + " missing=" + name));
  }

  /** A layout.yaml value, or the cannot-measure failure naming what is missing. */
  private static double layoutValue(Optional<Double> value, String name) throws LayoutException {
    return value.orElseThrow(() -> cannotMeasure(Reason.BOX_SIZE_MISSING, "missing=" + name));
  }

  /**
   * The placeholder's fonts.yaml key: its family, or "family Bold" when the text is bold
   * (fonts.yaml maps "Century Gothic Bold" to the bold face and gives it its own metrics).
   */
  private static String fontKey(Placeholder text) throws LayoutException {
    String family = text.fontFamily().orElseThrow(() -> cannotMeasure(Reason.FONT_FAMILY_MISSING));
    return text.bold() ? family + " Bold" : family;
  }

  /** The measurement font fonts.yaml names for the key. */
  private String measurementFamily(String key) throws LayoutException {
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

  private static LayoutException cannotMeasure(Reason reason) {
    return new LayoutException(reason, "");
  }

  private static LayoutException cannotMeasure(Reason reason, String detail) {
    return new LayoutException(reason, detail);
  }

  /**
   * The piece's blocks, one list per chapter: a verse whose chapter differs from the verse before
   * it begins a new list, and the reference ends the last list. Each list is paginated on its own,
   * so each starts a slide.
   */
  private List<List<Block>> chapters(Passage piece, Box box) {
    List<List<Verse>> verses = new ArrayList<>();
    for (Verse verse : piece.verses()) {
      if (verses.isEmpty() || verse.chapter() != verses.getLast().getLast().chapter()) {
        verses.add(new ArrayList<>());
      }
      verses.getLast().add(verse);
    }
    List<String> references = ChapterReferences.of(piece.canonicalReference(), verses);
    List<List<Block>> chapters = new ArrayList<>();
    for (int i = 0; i < verses.size(); i++) {
      List<Block> blocks = new ArrayList<>();
      for (Verse verse : verses.get(i)) {
        String number = Integer.toString(verse.number());
        String text = number + " " + verse.text().strip().replaceAll("\\s+", " ");
        blocks.add(block(text, number.length(), false, box));
      }
      blocks.add(block(DASH + references.get(i), 0, true, box));
      chapters.add(blocks);
    }
    return chapters;
  }

  private Block block(String text, int numberLength, boolean reference, Box box) {
    List<TextMeasurer.Line> lines =
        measurer.wrapLines(
            box.family(),
            text,
            box.size().fontSizePt(),
            reference ? box.referenceWidth() : box.wrapWidth());
    Paragraph paragraph = new Paragraph(text, numberLength, reference, lines);
    List<String> plain = lines.stream().map(TextMeasurer.Line::text).toList();
    return new Block(plain, reference, paragraph, false);
  }

  private PlannedSlide slide(String tag, Page page, Map<Paragraph, Integer> usedLines, Box box) {
    StringBuilder text = new StringBuilder();
    List<StyledRange> styles = new ArrayList<>();
    for (Block block : page.blocks()) {
      if (!text.isEmpty()) {
        text.append('\n');
      }
      Paragraph paragraph = (Paragraph) block.source();
      int start = text.length();
      int from = usedLines.getOrDefault(paragraph, 0);
      int to = from + block.lines().size();
      usedLines.put(paragraph, to);
      boolean whole = from == 0 && to == paragraph.lines().size();
      // A split part joins its own lines; a line ending mid-word joins the next with no space.
      text.append(
          whole ? paragraph.text() : TextMeasurer.join(paragraph.lines().subList(from, to)));
      if (start > 0) {
        // The gap the paginator counted before this paragraph, written so the slide matches.
        styles.add(
            new StyledRange(TEXT, start, text.length(), new Style.SpaceAbove(box.verseGap())));
      }
      if (paragraph.reference()) {
        styles.add(
            new StyledRange(
                TEXT, start, text.length(), new Style.AlignEnd(box.referenceRightIndent())));
      } else if (!block.continuation()) {
        styles.add(
            new StyledRange(
                TEXT, start, start + paragraph.numberLength(), new Style.Superscript()));
      }
    }
    return new PlannedSlide(
        tag,
        OptionalInt.empty(),
        Map.of(TEXT, text.toString()),
        styles,
        "",
        OptionalDouble.empty(),
        0);
  }
}
