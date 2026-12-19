package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutSettings;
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
import autoppt.core.model.VerseRange;
import autoppt.core.testing.U2;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

@U2
class PassageLayoutTest {

  private static final String TAG = "autoppt:title-text 2";
  private static final double SIZE = 28;
  private static final double WIDTH = 2000;
  private static final RowId ROW = new RowId("r1");

  /**
   * fonts.yaml's line height for Century Gothic in these tests. Every value is now set, with no
   * fallback to the measurement font's own (BR8.1, U3 plan Step 3); 1.25 times 28 is exactly 35.
   */
  private static final double LINE_HEIGHT = 1.25;

  private final TextMeasurer measurer = TextMeasurer.bundled();
  private final double line = LINE_HEIGHT * SIZE;
  private final LayoutSettings settings = settings(0, 0, 0, 18);
  private final FontMap fonts = fontsWith(metrics(1.0));

  /** The layout values the passage layout reads; the others are left out. */
  private static LayoutSettings settings(
      double verseGap, double safetyMargin, double sideInset, double referenceRightIndent) {
    return new LayoutSettings(
        Optional.of(verseGap),
        Optional.empty(),
        Optional.empty(),
        Optional.of(safetyMargin),
        Optional.of(sideInset),
        Optional.of(referenceRightIndent),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty());
  }

  /** Century Gothic's metrics with the test line height and the given width scale. */
  private static FontMetrics metrics(double widthScale) {
    return new FontMetrics(Optional.of(LINE_HEIGHT), Optional.of(widthScale));
  }

  /** A template whose {Text} box holds exactly the given number of lines. */
  private TemplateInfo templateHolding(int lines) {
    BoxSize box = new BoxSize(WIDTH, lines * line, SIZE);
    Placeholder text = new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic"));
    return template(text);
  }

  private static TemplateInfo template(Placeholder text) {
    TemplateSlide slide = new TemplateSlide("s2", List.of(TAG), List.of(text), Set.of());
    return new TemplateInfo("t", List.of(slide), List.of(), List.of());
  }

  /** A piece of one chapter (chapter 1), its verses numbered from 1. */
  private static Passage passage(String reference, String... verses) {
    List<Verse> list = new java.util.ArrayList<>();
    for (int i = 0; i < verses.length; i++) {
      list.add(new Verse(1, i + 1, verses[i]));
    }
    return new Passage(reference, reference, List.of(), list);
  }

  private PlannedRow layout(TemplateInfo template, Passage... pieces) throws LayoutException {
    return new PassageLayout(measurer, settings, fonts).layout(ROW, TAG, List.of(pieces), template);
  }

  private static String text(PlannedSlide slide) {
    return slide.replacements().get("{Text}");
  }

  @Test
  void oneShortVerseIsOneSlideWithTheReferenceLast() throws LayoutException {
    PlannedRow row = layout(templateHolding(4), passage("John 8:12", "I am the light"));

    assertThat(row.slides()).hasSize(1);
    assertThat(text(row.slides().getFirst())).isEqualTo("1 I am the light\n\u2014John 8:12");
    assertThat(row.slides().getFirst().templateTag()).isEqualTo(TAG);
    assertThat(row.slides().getFirst().notes()).isEmpty();
  }

  @Test
  void passageThatFillsExactlyOneSlideStaysOnOne() throws LayoutException {
    PlannedRow row = layout(templateHolding(3), passage("Ps 1:1-2", "a", "b"));

    assertThat(row.slides()).hasSize(1);
  }

  @Test
  void oneVerseTooLongMovesTheLastVerseToSlideTwo() throws LayoutException {
    PlannedRow row = layout(templateHolding(3), passage("Ps 1:1-3", "a", "b", "c"));

    assertThat(row.slides()).hasSize(2);
    assertThat(text(row.slides().get(0))).isEqualTo("1 a\n2 b");
    assertThat(text(row.slides().get(1))).isEqualTo("3 c\n\u2014Ps 1:1-3");
  }

  @Test
  void verseTallerThanASlideIsSplitAtALine() throws LayoutException {
    BoxSize box = new BoxSize(250, 2 * line, SIZE);
    TemplateInfo narrow =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));
    String longVerse = "and the earth was without form and void and darkness was upon the deep";

    PlannedRow row = layout(narrow, passage("Gen 1:2", longVerse));

    assertThat(row.slides()).hasSizeGreaterThan(2);
    assertThat(text(row.slides().getFirst())).doesNotContain("upon the deep");
    for (PlannedSlide slide : row.slides()) {
      assertThat(lineCount(text(slide), 250)).isLessThanOrEqualTo(2);
    }
    String all =
        row.slides().stream().map(PassageLayoutTest::text).reduce("", (a, b) -> a + " " + b);
    assertThat(all.replaceAll("\\s+", " ")).contains("without form").contains("\u2014Gen 1:2");
  }

  @Test
  void everySlideOfSeveralPassagesFitsItsBox() throws LayoutException {
    double width = 520;
    double gap = 6;
    double margin = 4;
    LayoutSettings spaced = settings(gap, margin, 0, 18);
    BoxSize box = new BoxSize(width, 5 * line + margin, SIZE);
    TemplateInfo template =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));
    Passage psalm =
        passage(
            "Ps 1:1-3",
            "Blessed is the man who walks not in the counsel of the wicked, nor stands in the way"
                + " of sinners, nor sits in the seat of scoffers",
            "but his delight is in the law of the Lord, and on his law he meditates day and night",
            "He is like a tree planted by streams of water that yields its fruit in its season,"
                + " and its leaf does not wither. In all that he does, he prospers.");
    Passage john = passage("John 3:16", "For God so loved the world, that he gave his only Son");

    PlannedRow row =
        new PassageLayout(measurer, spaced, fonts).layout(ROW, TAG, List.of(psalm, john), template);

    double capacity = box.heightPt() - margin;
    for (PlannedSlide slide : row.slides()) {
      String[] paragraphs = text(slide).split("\n");
      int lines = 0;
      for (String paragraph : paragraphs) {
        lines += lineCount(paragraph, width);
      }
      double height = lines * line + gap * (paragraphs.length - 1);
      assertThat(height).isLessThanOrEqualTo(capacity + 1e-6);
    }
  }

  @Test
  void aWordBrokenInsideIsJoinedBackWithoutASpace() throws LayoutException {
    String word = "Mahershalalhashbazmahershalalhashbazxxxx";
    BoxSize box = new BoxSize(80, 2 * line, SIZE);
    TemplateInfo narrow =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));

    PlannedRow row = layout(narrow, passage("Isa 8:1", word));

    String all = row.slides().stream().map(PassageLayoutTest::text).reduce("", String::concat);
    assertThat(all.replace("\n", "")).startsWith("1 " + word);
  }

  @Test
  void sideInsetIsTakenOffBothSidesOfTheWrapWidth() throws LayoutException {
    String verse = "I am the light of the world";
    double fits = measurer.width(TextMeasurer.BUNDLED_FAMILY, "1 " + verse, SIZE) + 5;
    BoxSize box = new BoxSize(fits, 2 * line, SIZE);
    TemplateInfo template =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));
    LayoutSettings inset = settings(0, 0, 10, 18);

    PlannedRow full = layout(template, passage("John 8:12", verse));
    PlannedRow narrowed =
        new PassageLayout(measurer, inset, fonts)
            .layout(ROW, TAG, List.of(passage("John 8:12", verse)), template);

    assertThat(full.slides()).hasSize(1);
    assertThat(narrowed.slides()).hasSize(2);
    assertThat(text(narrowed.slides().getFirst())).doesNotContain("\u2014");
  }

  /** The lines the paragraph wraps to at the given width. */
  private int lineCount(String paragraph, double width) {
    return measurer.wrap(TextMeasurer.BUNDLED_FAMILY, paragraph, SIZE, width).size();
  }

  @Test
  void twoPiecesGiveTwoSlidesWithTwoReferences() throws LayoutException {
    PlannedRow row = layout(templateHolding(6), passage("Ps 23:1", "a"), passage("Rom 8:28", "b"));

    assertThat(row.slides()).hasSize(2);
    assertThat(text(row.slides().get(0))).endsWith("\u2014Ps 23:1");
    assertThat(text(row.slides().get(1))).endsWith("\u2014Rom 8:28");
  }

  @Test
  void missingBoxSizeIsAProblemWithThePlainReason() {
    TemplateInfo noSize =
        template(new Placeholder("{Text}", Optional.empty(), Optional.of("Century Gothic")));

    assertThatThrownBy(() -> layout(noSize, passage("John 8:12", "a")))
        .isInstanceOf(LayoutException.class)
        .hasMessage("Couldn't measure the slide. Ask the developer.");
  }

  /** The reason the layout gives for the template, after checking the plain message. */
  private LayoutException failure(TemplateInfo template, String tag) {
    LayoutException[] thrown = new LayoutException[1];
    assertThatThrownBy(
            () ->
                new PassageLayout(measurer, settings, fonts)
                    .layout(ROW, tag, List.of(passage("John 3:16", "For God so loved")), template))
        .isInstanceOfSatisfying(LayoutException.class, e -> thrown[0] = e)
        .hasMessage("Couldn't measure the slide. Ask the developer.");
    return thrown[0];
  }

  private static TemplateInfo withText(Optional<BoxSize> box, Optional<String> family) {
    return template(new Placeholder("{Text}", box, family));
  }

  @Test
  void eachCannotMeasureCaseHasItsOwnReasonAndOnlyTemplateFactsInTheDetail() {
    Optional<BoxSize> box = Optional.of(new BoxSize(WIDTH, 4 * line, SIZE));
    Optional<String> gothic = Optional.of("Century Gothic");

    LayoutException noTag = failure(withText(box, gothic), "autoppt:other");
    assertThat(noTag.reason()).isEqualTo(LayoutException.Reason.TAG_MISSING);
    assertThat(noTag.detail()).isEqualTo("tag=autoppt:other");

    TemplateSlide noText =
        new TemplateSlide(
            "s2", List.of(TAG), List.of(new Placeholder("{Title}", box, gothic)), Set.of());
    assertThat(failure(new TemplateInfo("t", List.of(noText), List.of(), List.of()), TAG).reason())
        .isEqualTo(LayoutException.Reason.TEXT_PLACEHOLDER_MISSING);

    assertThat(failure(withText(Optional.empty(), gothic), TAG).reason())
        .isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);

    assertThat(failure(withText(box, Optional.empty()), TAG).reason())
        .isEqualTo(LayoutException.Reason.FONT_FAMILY_MISSING);

    LayoutException unknown = failure(withText(box, Optional.of("Comic Sans MS")), TAG);
    assertThat(unknown.reason()).isEqualTo(LayoutException.Reason.FONT_FAMILY_UNKNOWN);
    assertThat(unknown.detail()).isEqualTo("family=Comic Sans MS");

    LayoutException notBundled =
        assertLayoutFails(
            new PassageLayout(
                measurer, settings, new FontMap(Map.of("Century Gothic", "Not Bundled"))),
            withText(box, gothic));
    assertThat(notBundled.reason()).isEqualTo(LayoutException.Reason.MEASUREMENT_FONT_MISSING);
    assertThat(notBundled.detail()).isEqualTo("family=Century Gothic measurementFont=Not Bundled");

    LayoutException low = failure(withText(Optional.of(new BoxSize(WIDTH, 10, SIZE)), gothic), TAG);
    assertThat(low.reason()).isEqualTo(LayoutException.Reason.BOX_TOO_SMALL);
    assertThat(low.detail())
        .startsWith("widthPt=2000.0 heightPt=10.0 fontSizePt=28.0 lineHeightPt=");
    assertThat(low.detail()).doesNotContain("God").doesNotContain("John");
  }

  @Test
  void aMissingLayoutOrFontValueCannotBeMeasuredAndIsNeverGuessed() {
    TemplateInfo template = withText(Optional.of(new BoxSize(WIDTH, 4 * line, SIZE)), GOTHIC);
    LayoutSettings none =
        new LayoutSettings(
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty(),
            Optional.empty());

    LayoutException noLayout =
        assertLayoutFails(new PassageLayout(measurer, none, fonts), template);
    assertThat(noLayout.reason()).isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);
    assertThat(noLayout.detail()).startsWith("missing=");

    LayoutException noLineHeight =
        assertLayoutFails(
            new PassageLayout(
                measurer, settings, fontsWith(new FontMetrics(Optional.empty(), Optional.of(1.0)))),
            template);
    assertThat(noLineHeight.reason()).isEqualTo(LayoutException.Reason.FONT_FAMILY_UNKNOWN);
    assertThat(noLineHeight.detail()).isEqualTo("family=Century Gothic missing=lineHeight");

    LayoutException noWidthScale =
        assertLayoutFails(
            new PassageLayout(
                measurer,
                settings,
                fontsWith(new FontMetrics(Optional.of(LINE_HEIGHT), Optional.empty()))),
            template);
    assertThat(noWidthScale.detail()).isEqualTo("family=Century Gothic missing=widthScale");

    LayoutException noMetrics =
        assertLayoutFails(
            new PassageLayout(
                measurer,
                settings,
                new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY))),
            template);
    assertThat(noMetrics.reason()).isEqualTo(LayoutException.Reason.FONT_FAMILY_UNKNOWN);
  }

  private static LayoutException assertLayoutFails(PassageLayout layout, TemplateInfo template) {
    LayoutException[] thrown = new LayoutException[1];
    assertThatThrownBy(
            () -> layout.layout(ROW, TAG, List.of(passage("John 3:16", "For God")), template))
        .isInstanceOfSatisfying(LayoutException.class, e -> thrown[0] = e);
    return thrown[0];
  }

  @Test
  void boldTextIsMeasuredWithTheBoldMeasurementFont() throws LayoutException {
    BoxSize box = new BoxSize(WIDTH, 4 * line, SIZE);
    Placeholder bold =
        new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic"), true);
    FontMap both =
        new FontMap(
            Map.of(
                "Century Gothic", TextMeasurer.BUNDLED_FAMILY,
                "Century Gothic Bold", TextMeasurer.BUNDLED_BOLD_FAMILY),
            Map.of("Century Gothic", metrics(1.0), "Century Gothic Bold", metrics(1.0)));

    PlannedRow row =
        new PassageLayout(measurer, settings, both)
            .layout(ROW, TAG, List.of(passage("John 8:12", "light")), template(bold));
    LayoutException noBoldEntry = failure(template(bold), TAG);

    assertThat(row.slides()).hasSize(1);
    assertThat(noBoldEntry.reason()).isEqualTo(LayoutException.Reason.FONT_FAMILY_UNKNOWN);
    assertThat(noBoldEntry.detail()).isEqualTo("family=Century Gothic Bold");
  }

  @Test
  void referenceIsAlignedToTheEnd() throws LayoutException {
    PlannedSlide slide =
        layout(templateHolding(4), passage("John 8:12", "light")).slides().getFirst();
    String text = text(slide);
    int start = text.indexOf('\u2014');

    assertThat(slide.styledRanges())
        .contains(new StyledRange("{Text}", start, text.length(), new Style.AlignEnd(18)));
  }

  @Test
  void theReferenceIsMeasuredWithItsRightIndent() throws LayoutException {
    String reference = "\u2014Ps 1:1";
    double fits =
        Math.max(
                measurer.width(TextMeasurer.BUNDLED_FAMILY, reference, SIZE),
                measurer.width(TextMeasurer.BUNDLED_FAMILY, "1 a", SIZE))
            + 2;
    TemplateInfo template = withText(Optional.of(new BoxSize(fits, 2 * line, SIZE)), GOTHIC);
    LayoutSettings noIndent = settings(0, 0, 0, 0);
    LayoutSettings indent = settings(0, 0, 0, 10);

    PlannedRow flush =
        new PassageLayout(measurer, noIndent, fonts)
            .layout(ROW, TAG, List.of(passage("Ps 1:1", "a")), template);
    PlannedRow indented =
        new PassageLayout(measurer, indent, fonts)
            .layout(ROW, TAG, List.of(passage("Ps 1:1", "a")), template);

    assertThat(flush.slides()).hasSize(1);
    // With the indent the reference wraps to two lines and no longer fits under the verse.
    assertThat(indented.slides()).hasSize(2);
    assertThat(indented.slides().getLast().styledRanges())
        .contains(new StyledRange("{Text}", 0, reference.length(), new Style.AlignEnd(10)));
  }

  // The paragraph line spacing (manual test 2026-12-05: Psalm 119 overflowed its box at 105%).

  @Test
  void theTemplatesLineSpacingMultipliesTheLineHeight() throws LayoutException {
    BoxSize box = new BoxSize(WIDTH, 3 * line, SIZE);
    Passage psalm = passage("Ps 1:1-2", "a", "b");
    TemplateInfo single =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));
    TemplateInfo spaced =
        template(
            new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic"), false, 105));

    // Two verses and the reference are three lines: they fill the box at single spacing only.
    assertThat(layout(single, psalm).slides()).hasSize(1);
    PlannedRow row = layout(spaced, psalm);
    assertThat(row.slides()).hasSize(2);
    assertThat(text(row.slides().get(0))).isEqualTo("1 a");
    assertThat(text(row.slides().get(1))).isEqualTo("2 b\n\u2014Ps 1:1-2");
  }

  @Test
  void aBoxThatHoldsOneLineOnlyAtSingleSpacingCannotBeMeasured() {
    BoxSize box = new BoxSize(WIDTH, line * 1.02, SIZE);
    TemplateInfo spaced =
        template(
            new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic"), false, 105));

    LayoutException tooSmall = failure(spaced, TAG);

    assertThat(tooSmall.reason()).isEqualTo(LayoutException.Reason.BOX_TOO_SMALL);
    assertThat(tooSmall.detail()).contains("lineSpacingPercent=105.0");
  }

  @Test
  void aLineSpacingThatIsNotPositiveIsRefused() {
    assertThatThrownBy(
            () -> new Placeholder("{Text}", Optional.empty(), Optional.empty(), false, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // Font metrics from fonts.yaml (added 2026-12-05): Century Gothic's lines are taller than TeX
  // Gyre Adventor's, so the line is fonts.yaml's lineHeight times the font size (since U3 plan
  // Step 3 there is no measured line height to fall back on).

  private static FontMap fontsWith(FontMetrics metrics) {
    return new FontMap(
        Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY), Map.of("Century Gothic", metrics));
  }

  private PlannedRow layoutWith(FontMap map, TemplateInfo template, Passage piece)
      throws LayoutException {
    return new PassageLayout(measurer, settings, map).layout(ROW, TAG, List.of(piece), template);
  }

  @Test
  void theLineIsTheSetLineHeightTimesTheFontSizeAndTheLineSpacingStillApplies()
      throws LayoutException {
    FontMap tall = fontsWith(new FontMetrics(Optional.of(1.5), Optional.of(1.0)));
    double tallLine = 1.5 * SIZE;
    assertThat(tallLine).isGreaterThan(line);
    Passage psalm = passage("Ps 1:1-2", "a", "b");
    BoxSize exact = new BoxSize(WIDTH, 3 * tallLine, SIZE);
    BoxSize short1 = new BoxSize(WIDTH, 3 * tallLine - 1, SIZE);
    BoxSize spacedExact = new BoxSize(WIDTH, 3 * tallLine * 1.1, SIZE);

    assertThat(layoutWith(tall, withText(Optional.of(exact), GOTHIC), psalm).slides()).hasSize(1);
    assertThat(layoutWith(tall, withText(Optional.of(short1), GOTHIC), psalm).slides()).hasSize(2);
    TemplateInfo spaced =
        template(new Placeholder("{Text}", Optional.of(spacedExact), GOTHIC, false, 110));
    assertThat(layoutWith(tall, spaced, psalm).slides()).hasSize(1);
    TemplateInfo spacedShort =
        template(
            new Placeholder(
                "{Text}", Optional.of(new BoxSize(WIDTH, 3 * tallLine, SIZE)), GOTHIC, false, 110));
    assertThat(layoutWith(tall, spacedShort, psalm).slides()).hasSize(2);
  }

  @Test
  void aWidthScaleMultipliesTheMeasuredWidth() throws LayoutException {
    String verse = "I am the light of the world";
    double fits = measurer.width(TextMeasurer.BUNDLED_FAMILY, "1 " + verse, SIZE) + 2;
    Passage john = passage("John 8:12", verse);
    // At 1.2 times the width the verse needs two lines.
    assertThat(lineCount("1 " + verse, fits / 1.2)).isEqualTo(2);

    // The verse and the reference: two lines at the measured width, three at 1.2 times it.
    TemplateInfo twoLines = withText(Optional.of(new BoxSize(fits, 2 * line, SIZE)), GOTHIC);
    assertThat(layoutWith(fontsWith(metrics(1.0)), twoLines, john).slides()).hasSize(1);
    assertThat(layoutWith(fontsWith(metrics(1.2)), twoLines, john).slides()).hasSize(2);
  }

  @Test
  void theBoldEntrysMetricsAreUsedForBoldText() throws LayoutException {
    BoxSize box = new BoxSize(WIDTH, 2 * line, SIZE);
    Placeholder bold = new Placeholder("{Text}", Optional.of(box), GOTHIC, true);
    FontMap map =
        new FontMap(
            Map.of(
                "Century Gothic", TextMeasurer.BUNDLED_FAMILY,
                "Century Gothic Bold", TextMeasurer.BUNDLED_BOLD_FAMILY),
            Map.of("Century Gothic Bold", new FontMetrics(Optional.of(3.0), Optional.of(1.0))));

    // A line of 84 pt does not fit in a box of two measured lines: the bold metrics were used.
    assertThatThrownBy(() -> layoutWith(map, template(bold), passage("John 8:12", "light")))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_TOO_SMALL);
              assertThat(e.detail()).contains("lineHeightPt=84.0").contains("widthScale=1.00");
            });
  }

  private static final Optional<String> GOTHIC = Optional.of("Century Gothic");

  // The verse gap is written as space above (manual test 2026-12-05: measured, never written).

  @Test
  void everyParagraphAfterTheFirstOnASlideGetsTheVerseGapAsSpaceAbove() throws LayoutException {
    LayoutSettings gap = settings(6, 0, 0, 18);
    BoxSize box = new BoxSize(WIDTH, 3 * line + 2 * 6, SIZE);
    TemplateInfo template =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));

    PlannedRow row =
        new PassageLayout(measurer, gap, fonts)
            .layout(ROW, TAG, List.of(passage("Ps 1:1-3", "a", "b", "c")), template);

    // Three verses fill the box; the reference does not fit, so it takes verse 3 with it.
    PlannedSlide first = row.slides().get(0);
    assertThat(text(first)).isEqualTo("1 a\n2 b");
    assertThat(spaceAbove(first))
        .containsExactly(new StyledRange("{Text}", 4, 7, new Style.SpaceAbove(6)));
    PlannedSlide last = row.slides().getLast();
    assertThat(text(last)).isEqualTo("3 c\n\u2014Ps 1:1-3");
    assertThat(spaceAbove(last))
        .containsExactly(new StyledRange("{Text}", 4, 13, new Style.SpaceAbove(6)));
  }

  @Test
  void aVerseGapOfZeroIsWrittenToo() throws LayoutException {
    PlannedSlide slide =
        layout(templateHolding(4), passage("John 8:12", "light")).slides().getFirst();

    assertThat(spaceAbove(slide))
        .containsExactly(new StyledRange("{Text}", 8, 18, new Style.SpaceAbove(0)));
  }

  private static List<StyledRange> spaceAbove(PlannedSlide slide) {
    return slide.styledRanges().stream()
        .filter(r -> r.style() instanceof Style.SpaceAbove)
        .toList();
  }

  // A new chapter starts a new slide (David's rule, 2026-12-05).

  @Test
  void theFirstVerseOfANewChapterStartsANewSlide() throws LayoutException {
    Passage genesis =
        new Passage(
            "Gen 1:30-2:2",
            "Genesis 1:30\u20132:2",
            List.of(new VerseRange(1001030, 1002002)),
            List.of(
                new Verse(1, 30, "a"),
                new Verse(1, 31, "b"),
                new Verse(2, 1, "c"),
                new Verse(2, 2, "d")));

    PlannedRow row = layout(templateHolding(10), genesis);

    assertThat(row.slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly(
            "30 a\n31 b\n\u2014Genesis 1:30\u201331", "1 c\n2 d\n\u2014Genesis 2:1\u20132");
  }

  @Test
  void eachWholeChapterOfAPieceEndsWithItsOwnReference() throws LayoutException {
    Passage psalms =
        new Passage(
            "Ps 23-25",
            "Psalm 23\u201325",
            List.of(new VerseRange(19023001, 19025022)),
            List.of(new Verse(23, 1, "a"), new Verse(24, 1, "b"), new Verse(25, 1, "c")));

    PlannedRow row = layout(templateHolding(10), psalms, passage("Rom 8:28", "d"));

    assertThat(row.slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly(
            "1 a\n\u2014Psalm 23",
            "1 b\n\u2014Psalm 24",
            "1 c\n\u2014Psalm 25",
            "1 d\n\u2014Rom 8:28");
  }

  @Test
  void aChapterWithOneVerseIsReferencedAsChapterAndVerseAndANumberedBookIsKept()
      throws LayoutException {
    Passage john =
        new Passage(
            "1 Jn 4:21-5:1",
            "1 John 4:21\u20135:1",
            List.of(new VerseRange(62004021, 62005001)),
            List.of(new Verse(4, 21, "a"), new Verse(5, 1, "b")));

    assertThat(layout(templateHolding(10), john).slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly("21 a\n\u20141 John 4:21", "1 b\n\u20141 John 5:1");
  }

  @Test
  void theFirstVerseOfAPieceOpensItsFirstChapterAndAddsNoEmptySlide() throws LayoutException {
    Passage psalm =
        new Passage(
            "Ps 24",
            "Psalm 24",
            List.of(new VerseRange(19024001, 19024010)),
            List.of(new Verse(24, 1, "a")));

    assertThat(layout(templateHolding(4), psalm).slides()).hasSize(1);
  }

  @Test
  void verseNumberIsSuperscriptAndLineBreaksAreRemoved() throws LayoutException {
    PlannedSlide slide =
        layout(
                templateHolding(4),
                new Passage(
                    "Ps 23:10",
                    "Ps 23:10",
                    List.of(),
                    List.of(new Verse(23, 10, "The Lord\nis my\r\nshepherd"))))
            .slides()
            .getFirst();

    assertThat(text(slide)).startsWith("10 The Lord is my shepherd\n");
    assertThat(slide.styledRanges())
        .contains(new StyledRange("{Text}", 0, 2, new Style.Superscript()));
  }
}
