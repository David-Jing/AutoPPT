package autoppt.core.layout;

import autoppt.core.config.FontMap;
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
import java.util.OptionalInt;

/**
 * The thin passage layout of rule R20. The {Text} box's width, height and font size come from the
 * template; text is measured with the measurement font fonts.yaml names and wrapped at the box
 * width less layout.yaml's side inset on each side. Each verse is one paragraph (its number in
 * superscript, a space, the text with line breaks removed); paragraphs are separated by the verse
 * gap; each piece starts a new slide, and its reference is the last paragraph of its last slide,
 * aligned to the end. Bold text is measured with fonts.yaml's "family Bold" entry. When the slide
 * cannot be measured, the {@link LayoutException} carries a {@link LayoutException.Reason} code and
 * template facts for the log; the row shows only the plain message. U3 completes it.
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
  private record Box(String family, BoxSize size, double wrapWidth, Paginator paginator) {}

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
      for (Page page : box.paginator().paginate(blocks(piece, box))) {
        slides.add(slide(tag, page, usedLines));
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
    String family = measurementFamily(text);
    double line = measurer.lineHeight(family, size.fontSizePt());
    double capacity = size.heightPt() - settings.safetyMargin();
    double wrapWidth = size.widthPt() - 2 * settings.sideInset();
    if (capacity < line || wrapWidth <= 0) {
      throw cannotMeasure(
          Reason.BOX_TOO_SMALL,
          String.format(
              Locale.ROOT,
              "widthPt=%.1f heightPt=%.1f fontSizePt=%.1f lineHeightPt=%.1f safetyMarginPt=%.1f"
                  + " sideInsetPt=%.1f",
              size.widthPt(),
              size.heightPt(),
              size.fontSizePt(),
              line,
              settings.safetyMargin(),
              settings.sideInset()));
    }
    return new Box(family, size, wrapWidth, new Paginator(line, settings.verseGap(), capacity));
  }

  /**
   * The measurement font for the placeholder's font: fonts.yaml's entry for the family, or for
   * "family Bold" when the text is bold (fonts.yaml maps "Century Gothic Bold" to the bold face).
   */
  private String measurementFamily(Placeholder text) throws LayoutException {
    String family = text.fontFamily().orElseThrow(() -> cannotMeasure(Reason.FONT_FAMILY_MISSING));
    String key = text.bold() ? family + " Bold" : family;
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

  private List<Block> blocks(Passage piece, Box box) {
    List<Block> blocks = new ArrayList<>();
    for (Verse verse : piece.verses()) {
      String number = Integer.toString(verse.number());
      String text = number + " " + verse.text().strip().replaceAll("\\s+", " ");
      blocks.add(block(text, number.length(), false, box));
    }
    blocks.add(block(DASH + piece.canonicalReference(), 0, true, box));
    return blocks;
  }

  private Block block(String text, int numberLength, boolean reference, Box box) {
    List<TextMeasurer.Line> lines =
        measurer.wrapLines(box.family(), text, box.size().fontSizePt(), box.wrapWidth());
    Paragraph paragraph = new Paragraph(text, numberLength, reference, lines);
    List<String> plain = lines.stream().map(TextMeasurer.Line::text).toList();
    return new Block(plain, reference, paragraph, false);
  }

  private static PlannedSlide slide(String tag, Page page, Map<Paragraph, Integer> usedLines) {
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
      if (paragraph.reference()) {
        styles.add(new StyledRange(TEXT, start, text.length(), new Style.AlignEnd()));
      } else if (!block.continuation()) {
        styles.add(
            new StyledRange(
                TEXT, start, start + paragraph.numberLength(), new Style.Superscript()));
      }
    }
    return new PlannedSlide(tag, OptionalInt.empty(), Map.of(TEXT, text.toString()), styles, "");
  }
}
