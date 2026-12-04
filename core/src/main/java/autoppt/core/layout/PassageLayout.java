package autoppt.core.layout;

import autoppt.core.config.FontMap;
import autoppt.core.config.LayoutSettings;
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
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;

/**
 * The thin passage layout of rule R20. The {Text} box's width, height and font size come from the
 * template; text is measured with the measurement font fonts.yaml names. Each verse is one
 * paragraph (its number in superscript, a space, the text with line breaks removed); paragraphs are
 * separated by the verse gap; each piece starts a new slide, and its reference is the last
 * paragraph of its last slide, aligned to the end. U3 completes it.
 */
public final class PassageLayout {

  /** The placeholder the passage goes into. */
  public static final String TEXT = "{Text}";

  private static final String DASH = "\u2014";

  private final TextMeasurer measurer;
  private final LayoutSettings settings;
  private final FontMap fonts;

  public PassageLayout(TextMeasurer measurer, LayoutSettings settings, FontMap fonts) {
    this.measurer = measurer;
    this.settings = settings;
    this.fonts = fonts;
  }

  /** One paragraph and how to style it. */
  private record Paragraph(String text, int numberLength, boolean reference, int lineCount) {}

  /** The box to fill, already measured. */
  private record Box(String family, BoxSize size, Paginator paginator) {}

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
      for (Page page : box.paginator().paginate(blocks(piece, box))) {
        slides.add(slide(tag, page));
      }
    }
    return new PlannedRow(row, slides);
  }

  private Box measure(String tag, TemplateInfo template) throws LayoutException {
    TemplateSlide slide =
        template
            .slideWithTag(tag)
            .orElseThrow(() -> new LayoutException(LayoutException.CANNOT_MEASURE));
    Placeholder text =
        slide
            .placeholder(TEXT)
            .orElseThrow(() -> new LayoutException(LayoutException.CANNOT_MEASURE));
    BoxSize size =
        text.box().orElseThrow(() -> new LayoutException(LayoutException.CANNOT_MEASURE));
    String family =
        text.fontFamily()
            .flatMap(fonts::measurementFont)
            .filter(measurer::supports)
            .orElseThrow(() -> new LayoutException(LayoutException.CANNOT_MEASURE));
    double line = measurer.lineHeight(family, size.fontSizePt());
    double capacity = size.heightPt() - settings.safetyMargin();
    if (capacity < line) {
      throw new LayoutException(LayoutException.CANNOT_MEASURE);
    }
    return new Box(family, size, new Paginator(line, settings.verseGap(), capacity));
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
    List<String> lines =
        measurer.wrap(box.family(), text, box.size().fontSizePt(), box.size().widthPt());
    Paragraph paragraph = new Paragraph(text, numberLength, reference, lines.size());
    return new Block(lines, reference, paragraph, false);
  }

  private static PlannedSlide slide(String tag, Page page) {
    StringBuilder text = new StringBuilder();
    List<StyledRange> styles = new ArrayList<>();
    for (Block block : page.blocks()) {
      if (!text.isEmpty()) {
        text.append('\n');
      }
      Paragraph paragraph = (Paragraph) block.source();
      int start = text.length();
      boolean whole = !block.continuation() && block.lines().size() == paragraph.lineCount();
      text.append(whole ? paragraph.text() : String.join(" ", block.lines()));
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
