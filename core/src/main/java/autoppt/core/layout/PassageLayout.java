package autoppt.core.layout;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutKind;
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
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * The passage layout (functional-spec W1; BR1.3, BR1.4, BR2.1 to BR2.8, BR6.1).
 *
 * <p>Each piece of the field starts a slide, and so does each chapter within a piece, the chapter
 * being each verse's own. Each verse is one paragraph: its number in superscript, a tab, and the
 * text with line breaks removed; the paragraph hangs at the verse start, the larger of
 * layout.yaml's {@code verseTextStart} and the widest number of the whole row plus {@code
 * verseNumberGap} normal spaces ({@code wideVerseNumberGap} of them when any number of the row has
 * 3 digits), so every first word and every wrapped line start at the same place. The part of a
 * verse split across slides has no number and every one of its lines starts there too (Q7 A).
 * Paragraphs are separated by the verse gap, written as each later paragraph's space above. A
 * {@code passage} row ends each chapter with its reference line ({@link ChapterReferences}),
 * aligned to the end and kept {@code referenceRightIndent} from the right edge. Where the reference
 * line's slide has room, an empty paragraph (a blank line) takes the place of the verse gap above
 * it; this is decided after the slides are divided, so it never adds a slide or moves a verse. A
 * {@code passage} row writes the row's title, in capitals, on every slide (none when there is no
 * title: the Opening Passage); a {@code reference-passage} row has no reference line and is titled
 * per chapter with its reference. (Changed 2026-12-26, u4-service-builder code-generation, passage
 * layout feedback 32-33.) A piece whose verses the ESV all omits stops the row (BR2.8). Each title
 * is fitted once per chapter by the title rules ({@link Titles}): one line at the template size,
 * else 2 at the small size (set as the slide's {@code titleSize}), else cut with "…"; {Text} never
 * moves.
 *
 * <p>The {Text} box's width, height and font size come from the template; text is measured with the
 * measurement font fonts.yaml names, at the box width less the side inset on each side (and less
 * the verse start for a verse), with measured widths multiplied by the font's {@code widthScale}; a
 * line is the font's {@code lineHeight} times the font size, times the placeholder's line spacing.
 * No value has a fallback (BR8.1). When the slide cannot be measured, the {@link LayoutException}
 * carries a {@link LayoutException.Reason} and template facts for the log.
 */
public final class PassageLayout {

  /** The placeholder the passage goes into. */
  public static final String TEXT = "{Text}";

  /** The placeholder the title goes into. */
  public static final String TITLE = "{Title}";

  private static final String DASH = SlideText.REFERENCE_DASH;

  /**
   * The paginator's tolerance when it compares a height with a box. (Added 2026-12-26,
   * u4-service-builder code-generation, passage layout feedback 32-33.)
   */
  private static final double TOLERANCE = 1e-6;

  private final TextMeasurer measurer;
  private final LayoutSettings settings;
  private final FontMap fonts;

  /** A layout that measures with {@code measurer}, using the layout values and the font map. */
  public PassageLayout(TextMeasurer measurer, LayoutSettings settings, FontMap fonts) {
    this.measurer = measurer;
    this.settings = settings;
    this.fonts = fonts;
  }

  /**
   * One paragraph and its wrapped lines: a verse's lines are its text without the number, a
   * reference's are the whole line.
   */
  private record Paragraph(
      String number, String text, boolean reference, List<TextMeasurer.Line> lines) {}

  /**
   * The box to fill, already measured: {@code verseWidth} is the width a verse's text wraps at,
   * {@code referenceWidth} the reference line's, both unscaled; {@code start} is the verse start in
   * points; {@code line} is a line's height and {@code capacity} a slide's, as the paginator counts
   * them. (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33.)
   */
  private record Box(
      String family,
      BoxSize size,
      double verseWidth,
      double referenceWidth,
      double start,
      Paginator paginator,
      double line,
      double capacity,
      double verseGap,
      double referenceRightIndent) {}

  /**
   * The row's slides, one or more for each chapter of each piece.
   *
   * @param kind {@link LayoutKind#PASSAGE} or {@link LayoutKind#REFERENCE_PASSAGE}
   * @param title the row's title as typed, fitted and written on every slide of a {@code passage}
   *     row; empty for a row with no title (the Opening Passage); not used for a {@code
   *     reference-passage} row
   * @param titleSmallScale the slide type's titleSmallScale, used for a title on 2 lines (Q13)
   * @throws LayoutException with the plain reason when a piece's verses are all omitted or the
   *     slide cannot be measured
   */
  public PlannedRow layout(
      RowId row,
      LayoutKind kind,
      String tag,
      Optional<String> title,
      OptionalDouble titleSmallScale,
      List<Passage> pieces,
      TemplateInfo template)
      throws LayoutException {
    if (kind != LayoutKind.PASSAGE && kind != LayoutKind.REFERENCE_PASSAGE) {
      throw new IllegalArgumentException("not a passage kind: " + kind);
    }
    for (Passage piece : pieces) {
      // Before the leaves-out check, whose reason would be wrong here (BR2.9, Q22).
      if (ChapterReferences.crossesBooks(piece.parsedRanges())) {
        throw LayoutException.crossesBooks();
      }
      if (piece.verses().stream()
          .noneMatch(v -> ChapterReferences.inside(v, piece.parsedRanges()))) {
        throw LayoutException.esvOmits(piece.reference());
      }
    }
    Box box = measure(tag, template, pieces);
    TemplateSlide templateSlide = template.slideWithTag(tag).orElseThrow();
    Titles titles = new Titles(measurer, settings, fonts);
    List<PlannedSlide> slides = new ArrayList<>();
    for (Passage piece : pieces) {
      List<List<Verse>> chapters = chapters(piece);
      List<String> references = ChapterReferences.of(piece, chapters);
      for (int i = 0; i < chapters.size(); i++) {
        String reference = references.get(i);
        Optional<String> typed =
            kind == LayoutKind.REFERENCE_PASSAGE
                ? Optional.of(reference.replace('\u2013', '-'))
                : title;
        // The title is fitted once per chapter and is the same on each of its slides (BR6.2).
        Optional<Titles.Title> slideTitle =
            typed.isPresent()
                ? Optional.of(titles.fit(typed.get(), titleSmallScale, templateSlide))
                : Optional.empty();
        List<Block> blocks = blocks(chapters.get(i), box);
        if (kind == LayoutKind.PASSAGE) {
          blocks.add(referenceBlock(DASH + reference, box));
        }
        // How many lines of each paragraph earlier slides used, to rebuild split parts.
        Map<Paragraph, Integer> usedLines = new IdentityHashMap<>();
        for (Page page : box.paginator().paginate(blocks)) {
          slides.add(slide(tag, slideTitle, page, usedLines, box));
        }
      }
    }
    return new PlannedRow(row, slides);
  }

  /** The verses of a piece, one list per chapter: a new list at each change of chapter. */
  private static List<List<Verse>> chapters(Passage piece) {
    List<List<Verse>> chapters = new ArrayList<>();
    for (Verse verse : piece.verses()) {
      if (chapters.isEmpty() || verse.chapter() != chapters.getLast().getLast().chapter()) {
        chapters.add(new ArrayList<>());
      }
      chapters.getLast().add(verse);
    }
    return chapters;
  }

  private Box measure(String tag, TemplateInfo template, List<Passage> pieces)
      throws LayoutException {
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
    double verseTextStart = layoutValue(settings.verseTextStart(), "verseTextStart");
    double verseNumberScale = layoutValue(settings.verseNumberScale(), "verseNumberScale");
    double spacing = text.lineSpacingPercent();
    double single = lineHeight * size.fontSizePt();
    double line = single * spacing / 100;
    double capacity = size.heightPt() - safetyMargin;
    // BR1.3: the widest number of the whole row, as it is drawn raised (its width at the body size
    // times verseNumberScale, Q20), plus some normal spaces, or verseTextStart. There are
    // verseNumberGap spaces, or wideVerseNumberGap when any number of the row has 3 digits; only
    // the one the row uses has to be there. (Changed 2026-12-26, u4-service-builder
    // code-generation, passage layout feedback 32-33.)
    double widestNumber = 0;
    boolean threeDigits = false;
    for (Passage piece : pieces) {
      for (Verse verse : piece.verses()) {
        String number = Integer.toString(verse.number());
        widestNumber = Math.max(widestNumber, measurer.width(family, number, size.fontSizePt()));
        threeDigits |= verse.number() >= 100;
      }
    }
    double spaces =
        threeDigits
            ? layoutValue(settings.wideVerseNumberGap(), "wideVerseNumberGap")
            : layoutValue(settings.verseNumberGap(), "verseNumberGap");
    double space = measurer.width(family, " ", size.fontSizePt());
    double start =
        Math.max(verseTextStart, (widestNumber * verseNumberScale + spaces * space) * widthScale);
    // Measured widths times the width scale fit the box when the unscaled ones fit these widths.
    double wrapWidth = (size.widthPt() - 2 * sideInset) / widthScale;
    double verseWidth = wrapWidth - start / widthScale;
    if (capacity < line || verseWidth <= 0) {
      throw cannotMeasure(
          Reason.BOX_TOO_SMALL,
          String.format(
              Locale.ROOT,
              "widthPt=%.1f heightPt=%.1f fontSizePt=%.1f lineHeightPt=%.1f"
                  + " lineSpacingPercent=%.1f widthScale=%.2f safetyMarginPt=%.1f sideInsetPt=%.1f"
                  + " verseStartPt=%.1f",
              size.widthPt(),
              size.heightPt(),
              size.fontSizePt(),
              line,
              spacing,
              widthScale,
              safetyMargin,
              sideInset,
              start));
    }
    double referenceWidth = wrapWidth - referenceRightIndent / widthScale;
    return new Box(
        family,
        size,
        verseWidth,
        referenceWidth,
        start,
        new Paginator(line, verseGap, capacity),
        line,
        capacity,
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

  /** One block per verse of a chapter, its text measured at the verse width. */
  private List<Block> blocks(List<Verse> verses, Box box) {
    List<Block> blocks = new ArrayList<>();
    for (Verse verse : verses) {
      String number = Integer.toString(verse.number());
      String body = verse.text().strip().replaceAll("\\s+", " ");
      List<TextMeasurer.Line> lines =
          measurer.wrapLines(box.family(), body, box.size().fontSizePt(), box.verseWidth());
      Paragraph paragraph = new Paragraph(number, body, false, lines);
      blocks.add(new Block(plain(lines), false, paragraph, false));
    }
    return blocks;
  }

  /** The chapter's reference line, kept with the verse before it (BR2.4). */
  private Block referenceBlock(String text, Box box) {
    List<TextMeasurer.Line> lines =
        measurer.wrapLines(box.family(), text, box.size().fontSizePt(), box.referenceWidth());
    Paragraph paragraph = new Paragraph("", text, true, lines);
    return new Block(plain(lines), true, paragraph, false);
  }

  private static List<String> plain(List<TextMeasurer.Line> lines) {
    return lines.stream().map(TextMeasurer.Line::text).toList();
  }

  private PlannedSlide slide(
      String tag,
      Optional<Titles.Title> title,
      Page page,
      Map<Paragraph, Integer> usedLines,
      Box box) {
    StringBuilder text = new StringBuilder();
    List<StyledRange> styles = new ArrayList<>();
    for (Block block : page.blocks()) {
      if (!text.isEmpty()) {
        text.append('\n');
      }
      Paragraph paragraph = (Paragraph) block.source();
      // An empty paragraph before the reference in place of the verse gap, when the slide has room
      // for it; never before a reference that starts its slide. (Changed 2026-12-26,
      // u4-service-builder code-generation, passage layout feedback 32-33.)
      boolean blankLine = paragraph.reference() && !text.isEmpty() && blankLineFits(page, box);
      if (blankLine) {
        text.append('\n');
      }
      int start = text.length();
      int from = usedLines.getOrDefault(paragraph, 0);
      int to = from + block.lines().size();
      usedLines.put(paragraph, to);
      boolean whole = from == 0 && to == paragraph.lines().size();
      // A split part joins its own lines; a line ending mid-word joins the next with no space.
      String part =
          whole ? paragraph.text() : TextMeasurer.join(paragraph.lines().subList(from, to));
      boolean opensVerse = !paragraph.reference() && from == 0;
      // A verse's first part is the raised number, a tab, then the text.
      text.append(opensVerse ? paragraph.number() + "\t" + part : part);
      int end = text.length();
      if (start > 0 && !blankLine) {
        // The gap the paginator counted before this paragraph, written so the slide matches.
        styles.add(new StyledRange(TEXT, start, end, new Style.SpaceAbove(box.verseGap())));
      }
      if (paragraph.reference()) {
        styles.add(
            new StyledRange(TEXT, start, end, new Style.AlignEnd(box.referenceRightIndent())));
      } else if (opensVerse) {
        styles.add(
            new StyledRange(
                TEXT, start, start + paragraph.number().length(), new Style.Superscript()));
        styles.add(new StyledRange(TEXT, start, end, new Style.HangingIndent(box.start(), 0)));
      } else {
        // A later part has no number, and its first line starts at the verse start too (Q7 A).
        styles.add(
            new StyledRange(TEXT, start, end, new Style.HangingIndent(box.start(), box.start())));
      }
    }
    Map<String, String> replacements = new HashMap<>();
    replacements.put(TEXT, text.toString());
    title.ifPresent(t -> replacements.put(TITLE, t.text()));
    OptionalDouble titleSize = title.map(Titles.Title::size).orElse(OptionalDouble.empty());
    // Only a hymn moves {Text} for a 2-line title (BR6.2), so the shift here is always 0.
    return new PlannedSlide(tag, OptionalInt.empty(), replacements, styles, "", titleSize, 0);
  }

  /**
   * True when the page still fits its box with one blank line in place of the verse gap above the
   * reference. The page's height is counted as the paginator counts it: its lines, and a verse gap
   * between each two of its paragraphs. (Added 2026-12-26, u4-service-builder code-generation,
   * passage layout feedback 32-33.)
   */
  private static boolean blankLineFits(Page page, Box box) {
    int lines = page.blocks().stream().mapToInt(block -> block.lines().size()).sum();
    double height = lines * box.line() + box.verseGap() * (page.blocks().size() - 1);
    return height - box.verseGap() + box.line() <= box.capacity() + TOLERANCE;
  }
}
