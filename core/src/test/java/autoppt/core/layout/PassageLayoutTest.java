package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutKind;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

@U2
class PassageLayoutTest {

  private static final String TAG = "autoppt:title-text 2";
  private static final double SIZE = 28;
  private static final double WIDTH = 2000;
  private static final RowId ROW = new RowId("r1");
  private static final String FAMILY = TextMeasurer.BUNDLED_FAMILY;

  /**
   * fonts.yaml's line height for Century Gothic in these tests. Every value is now set, with no
   * fallback to the measurement font's own (BR8.1, U3 plan Step 3); 1.25 times 28 is exactly 35.
   */
  private static final double LINE_HEIGHT = 1.25;

  /** layout.yaml's verseNumberScale in these tests: a raised number's width over its full one. */
  private static final double NUMBER_SCALE = 0.65;

  private final TextMeasurer measurer = TextMeasurer.bundled();
  private final double line = LINE_HEIGHT * SIZE;
  private final LayoutSettings settings = settings(0, 0, 0, 18);
  private final FontMap fonts = fontsWith(metrics(1.0));

  /** The layout values the passage layout reads, with a verseTextStart of 0. */
  private static LayoutSettings settings(
      double verseGap, double safetyMargin, double sideInset, double referenceRightIndent) {
    return settings(verseGap, safetyMargin, sideInset, referenceRightIndent, 0);
  }

  /**
   * The layout values the passage layout reads; the others are left out. The verse number gaps are
   * David's: 2 spaces, or 1 when a number has 3 digits. (Changed 2026-12-26, u4-service-builder
   * code-generation, passage layout feedback 32-33.)
   */
  private static LayoutSettings settings(
      double verseGap,
      double safetyMargin,
      double sideInset,
      double referenceRightIndent,
      double verseTextStart) {
    return new LayoutSettings(
        Optional.of(verseGap),
        Optional.empty(),
        Optional.empty(),
        Optional.of(safetyMargin),
        Optional.of(sideInset),
        Optional.of(referenceRightIndent),
        Optional.of(verseTextStart),
        Optional.of(NUMBER_SCALE),
        Optional.of(2.0),
        Optional.of(1.0),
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
    return template(text, WIDTH);
  }

  /** A slide with the {Text} placeholder and a {Title} box {@code titleWidth} wide. */
  private static TemplateInfo template(Placeholder text, double titleWidth) {
    Placeholder title =
        new Placeholder("{Title}", Optional.of(new BoxSize(titleWidth, 60, TITLE_SIZE)), GOTHIC);
    TemplateSlide slide = new TemplateSlide("s2", List.of(TAG), List.of(text, title), Set.of());
    return new TemplateInfo("t", List.of(slide), List.of(), List.of());
  }

  private static final double TITLE_SIZE = 40;
  private static final double TITLE_SMALL = 32;

  /** The passage type's titleSmallScale (Q13): 40 pt times 0.8 gives TITLE_SMALL. */
  private static final OptionalDouble SCALE = OptionalDouble.of(0.8);

  private static final Pattern REFERENCE = Pattern.compile("(.+) (\\d+):(\\d+)(?:-(\\d+))?");

  /**
   * A piece of one chapter as ESV gives it: the reference (for example "Ps 1:1-3") is the canonical
   * reference, its chapter and first verse number the verses, and it is one parsed range.
   */
  private static Passage passage(String reference, String... verses) {
    Matcher m = REFERENCE.matcher(reference);
    assertThat(m.matches()).as("a test reference like 'Ps 1:1-3'").isTrue();
    int chapter = Integer.parseInt(m.group(2));
    int first = Integer.parseInt(m.group(3));
    List<Verse> list = new ArrayList<>();
    for (int i = 0; i < verses.length; i++) {
      list.add(new Verse(chapter, first + i, verses[i]));
    }
    int id = 1_000_000 + chapter * 1000 + first;
    return new Passage(
        reference, reference, List.of(new VerseRange(id, id + verses.length - 1)), list);
  }

  /** {@code count} short verses of one chapter, numbered from {@code first}. */
  private static List<Verse> verses(int chapter, int first, int count) {
    List<Verse> list = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      list.add(new Verse(chapter, first + i, "v"));
    }
    return list;
  }

  private static VerseRange range(int book, int chapter, int first, int lastChapter, int last) {
    int base = book * 1_000_000;
    return new VerseRange(base + chapter * 1000 + first, base + lastChapter * 1000 + last);
  }

  private PlannedRow layout(TemplateInfo template, Passage... pieces) throws LayoutException {
    return new PassageLayout(measurer, settings, fonts)
        .layout(ROW, LayoutKind.PASSAGE, TAG, Optional.empty(), SCALE, List.of(pieces), template);
  }

  private PlannedRow layout(LayoutKind kind, Optional<String> title, Passage... pieces)
      throws LayoutException {
    return new PassageLayout(measurer, settings, fonts)
        .layout(ROW, kind, TAG, title, SCALE, List.of(pieces), templateHolding(40));
  }

  private PlannedRow layoutWith(LayoutSettings values, TemplateInfo template, Passage... pieces)
      throws LayoutException {
    return new PassageLayout(measurer, values, fonts)
        .layout(ROW, LayoutKind.PASSAGE, TAG, Optional.empty(), SCALE, List.of(pieces), template);
  }

  private static String text(PlannedSlide slide) {
    return slide.replacements().get("{Text}");
  }

  private static String title(PlannedSlide slide) {
    return slide.replacements().get("{Title}");
  }

  /**
   * The verse start for a row whose widest number is {@code number}: its raised width (its width at
   * the body size times verseNumberScale) and 2 spaces, or 1 space when it has 3 digits (BR1.3,
   * Q20). (Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33.)
   */
  private double start(String number) {
    int spaces = number.length() >= 3 ? 1 : 2;
    return measurer.width(FAMILY, number, SIZE) * NUMBER_SCALE
        + spaces * measurer.width(FAMILY, " ", SIZE);
  }

  /**
   * The lines a planned paragraph takes in a box {@code width} wide: a verse or a continuation at
   * the verse start, the reference at the full width.
   */
  private int lines(String paragraph, double width, double start) {
    if (paragraph.startsWith("\u2014")) {
      return measurer.wrap(FAMILY, paragraph, SIZE, width).size();
    }
    String body = paragraph.substring(paragraph.indexOf('\t') + 1);
    return measurer.wrap(FAMILY, body, SIZE, width - start).size();
  }

  @Test
  void oneShortVerseIsOneSlideWithTheReferenceLast() throws LayoutException {
    PlannedRow row = layout(templateHolding(4), passage("John 8:12", "I am the light"));

    assertThat(row.slides()).hasSize(1);
    // A blank line before the reference, since it fits. (Changed 2026-12-26, u4-service-builder
    // code-generation, passage layout feedback 32-33.)
    assertThat(text(row.slides().getFirst())).isEqualTo("12\tI am the light\n\n\u2014John 8:12");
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
    assertThat(text(row.slides().get(0))).isEqualTo("1\ta\n2\tb");
    // Slide 2 has room for a blank line. (Changed 2026-12-26, u4-service-builder code-generation,
    // passage layout feedback 32-33.)
    assertThat(text(row.slides().get(1))).isEqualTo("3\tc\n\n\u2014Ps 1:1\u20133");
  }

  @Test
  void verseTallerThanASlideIsSplitAtALineAndItsLastLinesKeepTheReference() throws LayoutException {
    BoxSize box = new BoxSize(250, 2 * line, SIZE);
    TemplateInfo narrow =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));
    String longVerse = "and the earth was without form and void and darkness was upon the deep";

    PlannedRow row = layout(narrow, passage("Gen 1:2", longVerse));

    assertThat(row.slides()).hasSizeGreaterThan(2);
    assertThat(text(row.slides().getFirst())).startsWith("2\t").doesNotContain("upon the deep");
    for (PlannedSlide slide : row.slides()) {
      int lines = 0;
      for (String paragraph : text(slide).split("\n")) {
        lines += lines(paragraph, 250, start("2"));
      }
      assertThat(lines).isLessThanOrEqualTo(2);
    }
    // Q4: the reference never starts a slide; the verse's last line shares its slide.
    assertThat(text(row.slides().getLast())).contains("\n\u2014Gen 1:2");
    String all =
        row.slides().stream().map(PassageLayoutTest::text).reduce("", (a, b) -> a + " " + b);
    assertThat(all.replaceAll("\\s+", " ")).contains("without form").contains("\u2014Gen 1:2");
  }

  @Test
  void aContinuationOfASplitVerseHasNoNumberAndEveryLineStartsAtTheVerseStart()
      throws LayoutException {
    BoxSize box = new BoxSize(250, 2 * line, SIZE);
    TemplateInfo narrow =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));
    String longVerse = "and the earth was without form and void and darkness was upon the deep";
    double start = start("2");

    PlannedRow row = layout(narrow, passage("Gen 1:2", longVerse));

    PlannedSlide first = row.slides().getFirst();
    assertThat(first.styledRanges())
        .contains(new StyledRange("{Text}", 0, 1, new Style.Superscript()))
        .contains(
            new StyledRange("{Text}", 0, text(first).length(), new Style.HangingIndent(start, 0)));
    PlannedSlide second = row.slides().get(1);
    assertThat(text(second)).doesNotContain("\t");
    assertThat(second.styledRanges())
        .noneMatch(r -> r.style() instanceof Style.Superscript)
        .contains(
            new StyledRange(
                "{Text}", 0, text(second).length(), new Style.HangingIndent(start, start)));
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

    PlannedRow row = layoutWith(spaced, template, psalm, john);

    double capacity = box.heightPt() - margin;
    for (PlannedSlide slide : row.slides()) {
      String[] paragraphs = text(slide).split("\n");
      int lines = 0;
      for (String paragraph : paragraphs) {
        // An empty paragraph is the blank line before the reference. (Changed 2026-12-26,
        // u4-service-builder code-generation, passage layout feedback 32-33.)
        lines += paragraph.isEmpty() ? 1 : lines(paragraph, width, start("16"));
      }
      // The gaps are the ones written on the slide.
      double height = lines * line + gap * spaceAbove(slide).size();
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
    assertThat(all.replace("\n", "")).startsWith("1\t" + word);
  }

  @Test
  void sideInsetIsTakenOffBothSidesOfTheWrapWidth() throws LayoutException {
    String verse = "I am the light of the world";
    double fits = start("12") + measurer.width(FAMILY, verse, SIZE) + 5;
    BoxSize box = new BoxSize(fits, 2 * line, SIZE);
    TemplateInfo template =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));
    LayoutSettings inset = settings(0, 0, 10, 18);

    PlannedRow full = layout(template, passage("John 8:12", verse));
    PlannedRow narrowed = layoutWith(inset, template, passage("John 8:12", verse));

    assertThat(full.slides()).hasSize(1);
    assertThat(narrowed.slides()).hasSize(2);
    assertThat(text(narrowed.slides().getFirst())).doesNotContain("\u2014");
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
                    .layout(
                        ROW,
                        LayoutKind.PASSAGE,
                        tag,
                        Optional.empty(),
                        SCALE,
                        List.of(passage("John 3:16", "For God so loved")),
                        template))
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

  @Test
  void aMissingVerseTextStartCannotBeMeasured() {
    TemplateInfo template = withText(Optional.of(new BoxSize(WIDTH, 4 * line, SIZE)), GOTHIC);
    LayoutSettings noStart =
        new LayoutSettings(
            Optional.of(0.0),
            Optional.empty(),
            Optional.empty(),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(18.0),
            Optional.empty(),
            Optional.of(NUMBER_SCALE),
            Optional.of(2.0),
            Optional.of(1.0),
            Optional.empty(),
            Optional.empty(),
            Optional.empty());

    LayoutException e = assertLayoutFails(new PassageLayout(measurer, noStart, fonts), template);

    assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);
    assertThat(e.detail()).isEqualTo("missing=verseTextStart");
  }

  @Test
  void aMissingVerseNumberScaleCannotBeMeasured() {
    TemplateInfo template = withText(Optional.of(new BoxSize(WIDTH, 4 * line, SIZE)), GOTHIC);
    LayoutSettings noScale =
        new LayoutSettings(
            Optional.of(0.0),
            Optional.empty(),
            Optional.empty(),
            Optional.of(0.0),
            Optional.of(0.0),
            Optional.of(18.0),
            Optional.of(0.0),
            Optional.empty(),
            Optional.of(2.0),
            Optional.of(1.0),
            Optional.empty(),
            Optional.empty(),
            Optional.empty());

    LayoutException e = assertLayoutFails(new PassageLayout(measurer, noScale, fonts), template);

    assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);
    assertThat(e.detail()).isEqualTo("missing=verseNumberScale");
  }

  // The verse number gap. (Added 2026-12-26, u4-service-builder code-generation, passage layout
  // feedback 32-33.)

  /** The settings with these verse number gaps and nothing else changed. */
  private static LayoutSettings numberGaps(Optional<Double> gap, Optional<Double> wideGap) {
    return new LayoutSettings(
        Optional.of(0.0),
        Optional.empty(),
        Optional.empty(),
        Optional.of(0.0),
        Optional.of(0.0),
        Optional.of(18.0),
        Optional.of(0.0),
        Optional.of(NUMBER_SCALE),
        gap,
        wideGap,
        Optional.empty(),
        Optional.empty(),
        Optional.empty());
  }

  /** The hanging indent of the slide's first paragraph. */
  private static StyledRange firstHangingIndent(PlannedSlide slide) {
    return slide.styledRanges().stream()
        .filter(r -> r.style() instanceof Style.HangingIndent)
        .findFirst()
        .orElseThrow();
  }

  @Test
  void aRowOfOneAndTwoDigitNumbersStartsTwoSpacesAfterTheWidestTimesTheWidthScale()
      throws LayoutException {
    double number = Math.max(measurer.width(FAMILY, "9", SIZE), measurer.width(FAMILY, "10", SIZE));
    double space = measurer.width(FAMILY, " ", SIZE);
    double start = (number * NUMBER_SCALE + 2 * space) * 1.2;

    PlannedRow row =
        layoutWithFonts(
            fontsWith(metrics(1.2)), templateHolding(10), passage("Ps 1:9-10", "a", "b"));

    PlannedSlide slide = row.slides().getFirst();
    assertThat(slide.styledRanges())
        .filteredOn(r -> r.style() instanceof Style.HangingIndent)
        .extracting(StyledRange::style)
        .containsExactly(new Style.HangingIndent(start, 0), new Style.HangingIndent(start, 0));
  }

  @Test
  void aRowWithAThreeDigitNumberUsesOneSpaceForEveryVerseOfTheRow() throws LayoutException {
    // Psalm 119:100 makes the whole row use wideVerseNumberGap, the 1-digit piece too.
    double number =
        Math.max(measurer.width(FAMILY, "99", SIZE), measurer.width(FAMILY, "100", SIZE));
    double start = number * NUMBER_SCALE + measurer.width(FAMILY, " ", SIZE);

    PlannedRow row =
        layout(templateHolding(10), passage("Ps 1:1", "c"), passage("Ps 119:99-100", "a", "b"));

    assertThat(row.slides())
        .hasSize(2)
        .allSatisfy(
            slide ->
                assertThat(firstHangingIndent(slide).style())
                    .isEqualTo(new Style.HangingIndent(start, 0)));
  }

  /**
   * A long verse split over narrow slides hangs at {@code start}: its wrapped lines on the first
   * slide, and every line of the split part on the next.
   */
  private void assertSplitVerseHangsAt(String reference, double start) throws LayoutException {
    TemplateInfo narrow = withText(Optional.of(new BoxSize(250, 2 * line, SIZE)), GOTHIC);
    String longVerse = "and the earth was without form and void and darkness was upon the deep";

    PlannedRow row = layout(narrow, passage(reference, longVerse));

    assertThat(firstHangingIndent(row.slides().get(0)).style())
        .as(reference)
        .isEqualTo(new Style.HangingIndent(start, 0));
    assertThat(firstHangingIndent(row.slides().get(1)).style())
        .as(reference)
        .isEqualTo(new Style.HangingIndent(start, start));
  }

  @Test
  void theLaterLinesAndASplitPartHangAtTheStartWithTheRowsGap() throws LayoutException {
    double space = measurer.width(FAMILY, " ", SIZE);
    double twoDigits = measurer.width(FAMILY, "10", SIZE) * NUMBER_SCALE;
    double threeDigits = measurer.width(FAMILY, "100", SIZE) * NUMBER_SCALE;

    assertSplitVerseHangsAt("Ps 119:10", twoDigits + 2 * space);
    assertSplitVerseHangsAt("Ps 119:100", threeDigits + space);
  }

  @Test
  void aMissingVerseNumberGapStopsARowOfOneAndTwoDigitNumbersOnly() throws LayoutException {
    LayoutSettings noGap = numberGaps(Optional.empty(), Optional.of(1.0));
    TemplateInfo template = templateHolding(4);

    LayoutException e = assertLayoutFails(new PassageLayout(measurer, noGap, fonts), template);

    assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);
    assertThat(e.detail()).isEqualTo("missing=verseNumberGap");
    // A row with a 3-digit number does not need it.
    assertThat(layoutWith(noGap, template, passage("Ps 119:100", "a")).slides()).hasSize(1);
  }

  @Test
  void aMissingWideVerseNumberGapStopsARowWithAThreeDigitNumberOnly() throws LayoutException {
    LayoutSettings noWideGap = numberGaps(Optional.of(2.0), Optional.empty());
    TemplateInfo template = templateHolding(4);

    assertThatThrownBy(() -> layoutWith(noWideGap, template, passage("Ps 119:100", "a")))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);
              assertThat(e.detail()).isEqualTo("missing=wideVerseNumberGap");
            });
    // A row of 1- and 2-digit numbers does not need it.
    assertThat(layoutWith(noWideGap, template, passage("Ps 1:1", "a")).slides()).hasSize(1);
  }

  // The blank line before the chapter's reference line. (Added 2026-12-26, u4-service-builder
  // code-generation, passage layout feedback 32-33.)

  @Test
  void aShortChapterWithRoomGetsABlankLineBeforeTheReferenceAndNoSpaceAboveThere()
      throws LayoutException {
    PlannedRow row =
        layoutWith(settings(6, 0, 0, 18), templateHolding(10), passage("Ps 1:1-2", "a", "b"));

    PlannedSlide slide = row.slides().getFirst();
    assertThat(text(slide)).isEqualTo("1\ta\n2\tb\n\n\u2014Ps 1:1\u20132");
    // Only verse 2 has the gap: the empty paragraph (at 8) and the reference (9 to 18) have none.
    assertThat(spaceAbove(slide))
        .containsExactly(new StyledRange("{Text}", 4, 7, new Style.SpaceAbove(6)));
    assertThat(slide.styledRanges()).noneMatch(r -> r.start() <= 8 && r.end() > 8);
    assertThat(slide.styledRanges())
        .contains(new StyledRange("{Text}", 9, 18, new Style.AlignEnd(18)));
  }

  /** The one slide of two short verses and their reference, in a box {@code height} high. */
  private PlannedSlide twoVersesInABoxOf(double height, double gap) throws LayoutException {
    TemplateInfo template = withText(Optional.of(new BoxSize(WIDTH, height, SIZE)), GOTHIC);
    Passage psalm = passage("Ps 1:1-2", "a", "b");
    PlannedRow row = layoutWith(settings(gap, 0, 0, 18), template, psalm);
    assertThat(row.slides()).hasSize(1);
    return row.slides().getFirst();
  }

  @Test
  void theBlankLineIsAddedOnlyWhenOneMoreLineFitsInPlaceOfTheGap() throws LayoutException {
    double gap = 6;
    // Two verses and the reference fill 3 lines and 2 gaps; with the blank line, 4 lines and 1 gap.
    double exactlyFull = 3 * line + 2 * gap;
    double blankFits = 4 * line + gap;

    for (double height : List.of(exactlyFull, blankFits - 1)) {
      PlannedSlide slide = twoVersesInABoxOf(height, gap);

      assertThat(text(slide)).as("height %s", height).isEqualTo("1\ta\n2\tb\n\u2014Ps 1:1\u20132");
      assertThat(spaceAbove(slide))
          .as("height %s", height)
          .containsExactly(
              new StyledRange("{Text}", 4, 7, new Style.SpaceAbove(gap)),
              new StyledRange("{Text}", 8, 17, new Style.SpaceAbove(gap)));
    }
    assertThat(text(twoVersesInABoxOf(blankFits, gap)))
        .isEqualTo("1\ta\n2\tb\n\n\u2014Ps 1:1\u20132");
  }

  @Test
  void theBlankLineNeverAddsASlideOrMovesAVerse() throws LayoutException {
    TemplateInfo template = withText(Optional.of(new BoxSize(WIDTH, 5 * line, SIZE)), GOTHIC);
    String[] verses = {"v", "v", "v", "v", "v", "v", "v", "v", "v", "v", "v", "v"};

    PlannedRow row = layoutWith(settings(6, 0, 0, 18), template, passage("Ps 1:1-12", verses));

    // The pages the paginator gives (4 paragraphs fit, the reference takes verses 11 and 12 with
    // it, then the pages are balanced), as before there was a blank line.
    assertThat(row.slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly(
            "1\tv\n2\tv\n3\tv\n4\tv",
            "5\tv\n6\tv\n7\tv",
            "8\tv\n9\tv\n10\tv",
            "11\tv\n12\tv\n\n\u2014Ps 1:1\u201312");
  }

  @Test
  void aReferenceThatIsTheFirstParagraphOnItsSlideGetsNoBlankLine() throws LayoutException {
    // With a gap of 20 the verse and the reference do not share a box of 2 lines and 10, and a
    // blank line above the reference alone would fit.
    TemplateInfo template = withText(Optional.of(new BoxSize(WIDTH, 2 * line + 10, SIZE)), GOTHIC);

    PlannedRow row = layoutWith(settings(20, 0, 0, 18), template, passage("John 8:12", "light"));

    assertThat(row.slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly("12\tlight", "\u2014John 8:12");
  }

  @Test
  void aReferencePassageRowGetsNoBlankLine() throws LayoutException {
    PlannedRow row =
        layout(LayoutKind.REFERENCE_PASSAGE, Optional.empty(), passage("Ps 1:1-2", "a", "b"));

    assertThat(row.slides()).extracting(PassageLayoutTest::text).containsExactly("1\ta\n2\tb");
  }

  private static LayoutException assertLayoutFails(PassageLayout layout, TemplateInfo template) {
    LayoutException[] thrown = new LayoutException[1];
    assertThatThrownBy(
            () ->
                layout.layout(
                    ROW,
                    LayoutKind.PASSAGE,
                    TAG,
                    Optional.empty(),
                    SCALE,
                    List.of(passage("John 3:16", "For God")),
                    template))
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

    PlannedRow row = layoutWithFonts(both, template(bold), passage("John 8:12", "light"));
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
    String reference = "\u2014Ps 1:1\u20132";
    double fits =
        Math.max(
                measurer.width(FAMILY, reference, SIZE),
                start("2") + measurer.width(FAMILY, "a", SIZE))
            + 2;
    TemplateInfo template = withText(Optional.of(new BoxSize(fits, 3 * line, SIZE)), GOTHIC);
    Passage psalm = passage("Ps 1:1-2", "a", "b");

    PlannedRow flush = layoutWith(settings(0, 0, 0, 0), template, psalm);
    PlannedRow indented = layoutWith(settings(0, 0, 0, 10), template, psalm);

    assertThat(flush.slides()).hasSize(1);
    // With the indent the reference wraps to two lines and no longer fits under both verses.
    assertThat(indented.slides()).hasSize(2);
    String last = text(indented.slides().getLast());
    assertThat(last).startsWith("2\tb\n");
    assertThat(indented.slides().getLast().styledRanges())
        .contains(
            new StyledRange(
                "{Text}", last.indexOf('\u2014'), last.length(), new Style.AlignEnd(10)));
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
    assertThat(text(row.slides().get(0))).isEqualTo("1\ta");
    assertThat(text(row.slides().get(1))).isEqualTo("2\tb\n\u2014Ps 1:1\u20132");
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

  private PlannedRow layoutWithFonts(FontMap map, TemplateInfo template, Passage piece)
      throws LayoutException {
    return new PassageLayout(measurer, settings, map)
        .layout(ROW, LayoutKind.PASSAGE, TAG, Optional.empty(), SCALE, List.of(piece), template);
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

    assertThat(layoutWithFonts(tall, withText(Optional.of(exact), GOTHIC), psalm).slides())
        .hasSize(1);
    assertThat(layoutWithFonts(tall, withText(Optional.of(short1), GOTHIC), psalm).slides())
        .hasSize(2);
    TemplateInfo spaced =
        template(new Placeholder("{Text}", Optional.of(spacedExact), GOTHIC, false, 110));
    assertThat(layoutWithFonts(tall, spaced, psalm).slides()).hasSize(1);
    TemplateInfo spacedShort =
        template(
            new Placeholder(
                "{Text}", Optional.of(new BoxSize(WIDTH, 3 * tallLine, SIZE)), GOTHIC, false, 110));
    assertThat(layoutWithFonts(tall, spacedShort, psalm).slides()).hasSize(2);
  }

  @Test
  void aWidthScaleMultipliesTheMeasuredWidth() throws LayoutException {
    String verse = "I am the light of the world";
    double fits = start("12") + measurer.width(FAMILY, verse, SIZE) + 2;
    Passage john = passage("John 8:12", verse);
    // At 1.2 times the width the verse needs two lines.
    assertThat(measurer.wrap(FAMILY, verse, SIZE, fits / 1.2 - start("12"))).hasSize(2);

    // The verse and the reference: two lines at the measured width, three at 1.2 times it.
    TemplateInfo twoLines = withText(Optional.of(new BoxSize(fits, 2 * line, SIZE)), GOTHIC);
    assertThat(layoutWithFonts(fontsWith(metrics(1.0)), twoLines, john).slides()).hasSize(1);
    assertThat(layoutWithFonts(fontsWith(metrics(1.2)), twoLines, john).slides()).hasSize(2);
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
    assertThatThrownBy(() -> layoutWithFonts(map, template(bold), passage("John 8:12", "light")))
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
    // Two paragraphs a slide, so the reference's slide has no room for a blank line. (Changed
    // 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33.)
    BoxSize box = new BoxSize(WIDTH, 2 * line + 6, SIZE);
    TemplateInfo template =
        template(new Placeholder("{Text}", Optional.of(box), Optional.of("Century Gothic")));

    PlannedRow row = layoutWith(gap, template, passage("Ps 1:1-3", "a", "b", "c"));

    // Two verses fill the box; verse 3 and the reference share the next slide.
    PlannedSlide first = row.slides().get(0);
    assertThat(text(first)).isEqualTo("1\ta\n2\tb");
    assertThat(spaceAbove(first))
        .containsExactly(new StyledRange("{Text}", 4, 7, new Style.SpaceAbove(6)));
    PlannedSlide last = row.slides().getLast();
    assertThat(text(last)).isEqualTo("3\tc\n\u2014Ps 1:1\u20133");
    assertThat(spaceAbove(last))
        .containsExactly(new StyledRange("{Text}", 4, 13, new Style.SpaceAbove(6)));
  }

  @Test
  void aVerseGapOfZeroIsWrittenToo() throws LayoutException {
    // A full box, so there is no blank line in place of the gap. (Changed 2026-12-26,
    // u4-service-builder code-generation, passage layout feedback 32-33.)
    PlannedSlide slide =
        layout(templateHolding(2), passage("John 8:12", "light")).slides().getFirst();

    assertThat(spaceAbove(slide))
        .containsExactly(new StyledRange("{Text}", 9, 19, new Style.SpaceAbove(0)));
  }

  private static List<StyledRange> spaceAbove(PlannedSlide slide) {
    return slide.styledRanges().stream()
        .filter(r -> r.style() instanceof Style.SpaceAbove)
        .toList();
  }

  // A new chapter starts a new slide (David's rule, 2026-12-05); the chapter is the verse's own.

  @Test
  void theFirstVerseOfANewChapterStartsANewSlide() throws LayoutException {
    Passage genesis =
        new Passage(
            "Gen 1:30-2:2",
            "Genesis 1:30\u20132:2",
            List.of(range(1, 1, 30, 2, 2)),
            List.of(
                new Verse(1, 30, "a"),
                new Verse(1, 31, "b"),
                new Verse(2, 1, "c"),
                new Verse(2, 2, "d")));

    PlannedRow row = layout(templateHolding(10), genesis);

    // Changed 2026-12-26, u4-service-builder code-generation, passage layout feedback 32-33: the
    // blank line, here and in the references below.
    assertThat(row.slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly(
            "30\ta\n31\tb\n\n\u2014Genesis 1:30\u201331", "1\tc\n2\td\n\n\u2014Genesis 2:1\u20132");
  }

  @Test
  void wholeChaptersGiveTheFullChapterAndVersesAndPsalmsIsWrittenPsalm() throws LayoutException {
    List<Verse> verses = new ArrayList<>(verses(1, 1, 6));
    verses.addAll(verses(2, 1, 12));
    Passage psalms =
        new Passage("Psalm 1-2", "Psalms 1\u20132", List.of(range(19, 1, 1, 2, 12)), verses);

    PlannedRow row = layout(templateHolding(20), psalms, passage("Rom 8:28", "d"));

    assertThat(row.slides())
        .extracting(slide -> text(slide).substring(text(slide).lastIndexOf('\n') + 1))
        .containsExactly("\u2014Psalm 1:1\u20136", "\u2014Psalm 2:1\u201312", "\u2014Rom 8:28");
  }

  @Test
  void aParsedRangePastTheChaptersLastVerseIsClippedToTheLastVerseReturned()
      throws LayoutException {
    // ESV parses "Psalm 23:1-10" as running to verse 10, but Psalm 23 has 6 verses (BR2.7).
    Passage psalm =
        new Passage(
            "Psalm 23:1-10", "Psalm 23", List.of(range(19, 23, 1, 23, 10)), verses(23, 1, 6));

    PlannedRow passage = layout(templateHolding(20), psalm);
    PlannedRow titled = layout(LayoutKind.REFERENCE_PASSAGE, Optional.empty(), psalm);

    String text = text(passage.slides().getLast());
    assertThat(text.substring(text.lastIndexOf('\n') + 1)).isEqualTo("\u2014Psalm 23:1\u20136");
    assertThat(titled.slides()).extracting(PassageLayoutTest::title).containsOnly("PSALM 23:1-6");
  }

  @Test
  void aChapterWithOneVerseIsReferencedAsChapterAndVerseAndANumberedBookIsKept()
      throws LayoutException {
    Passage john =
        new Passage(
            "1 Jn 4:21-5:1",
            "1 John 4:21\u20135:1",
            List.of(range(62, 4, 21, 5, 1)),
            List.of(new Verse(4, 21, "a"), new Verse(5, 1, "b")));

    assertThat(layout(templateHolding(10), john).slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly("21\ta\n\n\u20141 John 4:21", "1\tb\n\n\u20141 John 5:1");
  }

  @Test
  void theFirstVerseOfAPieceOpensItsFirstChapterAndAddsNoEmptySlide() throws LayoutException {
    Passage psalm =
        new Passage(
            "Ps 24", "Psalm 24", List.of(range(19, 24, 1, 24, 1)), List.of(new Verse(24, 1, "a")));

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
                    List.of(range(19, 23, 10, 23, 10)),
                    List.of(new Verse(23, 10, "The Lord\nis my\r\nshepherd"))))
            .slides()
            .getFirst();

    assertThat(text(slide)).startsWith("10\tThe Lord is my shepherd\n");
    assertThat(slide.styledRanges())
        .contains(new StyledRange("{Text}", 0, 2, new Style.Superscript()));
  }

  // The verse start (BR1.3, BR1.4) and the hanging indent with a tab (U3 Step 6).

  @Test
  void everyVerseHangsAtTheWidestNumberOfTheWholeRowPlusASpace() throws LayoutException {
    Passage psalm119 =
        new Passage(
            "Ps 119:175-176",
            "Psalm 119:175\u2013176",
            List.of(range(19, 119, 175, 119, 176)),
            List.of(new Verse(119, 175, "a"), new Verse(119, 176, "b")));
    double start = Math.max(Math.max(start("175"), start("176")), start("1"));

    PlannedRow row = layout(templateHolding(10), psalm119, passage("Ps 1:1", "c"));

    for (PlannedSlide slide : row.slides()) {
      String text = text(slide);
      int end = text.indexOf('\n');
      assertThat(slide.styledRanges())
          .contains(new StyledRange("{Text}", 0, end, new Style.HangingIndent(start, 0)));
    }
    assertThat(text(row.slides().getLast())).startsWith("1\tc\n");
  }

  @Test
  void theVerseStartIsTheRaisedNumberWidthTimesTheScalePlusOneSpace() throws LayoutException {
    // Q20: the number is written raised, which Google draws smaller than the body size.
    double number = measurer.width(FAMILY, "176", SIZE);
    double space = measurer.width(FAMILY, " ", SIZE);
    Passage verse =
        new Passage(
            "Ps 119:176",
            "Psalm 119:176",
            List.of(range(19, 119, 176, 119, 176)),
            List.of(new Verse(119, 176, "b")));

    for (double scale : List.of(0.65, 0.5, 1.0)) {
      LayoutSettings values =
          new LayoutSettings(
              Optional.of(0.0),
              Optional.empty(),
              Optional.empty(),
              Optional.of(0.0),
              Optional.of(0.0),
              Optional.of(18.0),
              Optional.of(0.0),
              Optional.of(scale),
              Optional.of(2.0),
              Optional.of(1.0),
              Optional.empty(),
              Optional.empty(),
              Optional.empty());

      PlannedSlide slide = layoutWith(values, templateHolding(10), verse).slides().getFirst();

      String text = text(slide);
      assertThat(slide.styledRanges())
          .as("scale %s", scale)
          .contains(
              new StyledRange(
                  "{Text}",
                  0,
                  text.indexOf('\n'),
                  new Style.HangingIndent(number * scale + space, 0)));
    }
  }

  @Test
  void verseTextStartIsUsedWhenItIsWiderThanTheNumbers() throws LayoutException {
    String verse = "I am the light of the world";
    double fits = start("12") + measurer.width(FAMILY, verse, SIZE) + 5;
    TemplateInfo template = withText(Optional.of(new BoxSize(fits, 4 * line, SIZE)), GOTHIC);

    PlannedRow narrow = layoutWith(settings(0, 0, 0, 18, 0), template, passage("John 8:12", verse));
    PlannedRow wide = layoutWith(settings(0, 0, 0, 18, 60), template, passage("John 8:12", verse));

    String text = text(wide.slides().getFirst());
    assertThat(wide.slides().getFirst().styledRanges())
        .contains(new StyledRange("{Text}", 0, text.indexOf('\n'), new Style.HangingIndent(60, 0)));
    // At 60 pt the verse no longer fits on one line beside the start.
    assertThat(measurer.wrap(FAMILY, verse, SIZE, fits - 60)).hasSize(2);
    assertThat(narrow.slides()).hasSize(1);
    assertThat(wide.slides()).hasSize(1);
    assertThat(text(narrow.slides().getFirst())).startsWith("12\tI am the light of the world\n");
  }

  // Titles and references by kind (BR2.4 to BR2.8, BR6.1; the corner sweep).

  @Test
  void genesisOneToTwoOnABiblePassageRowKeepsItsTitleOnEverySlideInCapitals()
      throws LayoutException {
    List<Verse> verses = new ArrayList<>(verses(1, 1, 31));
    verses.addAll(verses(2, 1, 25));
    Passage genesis =
        new Passage("Genesis 1-2", "Genesis 1\u20132", List.of(range(1, 1, 1, 2, 25)), verses);

    PlannedRow row = layout(LayoutKind.PASSAGE, Optional.of("Monthly Scripture"), genesis);

    assertThat(row.slides()).extracting(PassageLayoutTest::title).containsOnly("MONTHLY SCRIPTURE");
    assertThat(text(row.slides().get(0))).endsWith("\n\u2014Genesis 1:1\u201331");
    assertThat(text(row.slides().get(1))).endsWith("\n\u2014Genesis 2:1\u201325");
  }

  @Test
  void genesisOneToTwoOnACallToWorshipRowIsTitledByChapterWithNoReferenceLine()
      throws LayoutException {
    List<Verse> verses = new ArrayList<>(verses(1, 1, 31));
    verses.addAll(verses(2, 1, 25));
    Passage genesis =
        new Passage("Genesis 1-2", "Genesis 1\u20132", List.of(range(1, 1, 1, 2, 25)), verses);

    PlannedRow row = layout(LayoutKind.REFERENCE_PASSAGE, Optional.of("Call to Worship"), genesis);

    assertThat(row.slides())
        .extracting(PassageLayoutTest::title)
        .containsExactly("GENESIS 1:1-31", "GENESIS 2:1-25");
    assertThat(row.slides())
        .extracting(PassageLayoutTest::text)
        .noneMatch(t -> t.contains("\u2014"));
    assertThat(text(row.slides().get(1))).endsWith("25\tv");
  }

  @Test
  void aPieceThatIsNotContinuousKeepsEsvsReferenceAndItsVersesShareASlide() throws LayoutException {
    Passage john =
        new Passage(
            "John 3:16, 18",
            "John 3:16, 18",
            List.of(range(43, 3, 16, 3, 16), range(43, 3, 18, 3, 18)),
            List.of(new Verse(3, 16, "a"), new Verse(3, 18, "b")));

    PlannedRow passage = layout(LayoutKind.PASSAGE, Optional.of("Bible Passage"), john);
    PlannedRow titled = layout(LayoutKind.REFERENCE_PASSAGE, Optional.empty(), john);

    assertThat(passage.slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly("16\ta\n18\tb\n\n\u2014John 3:16, 18");
    assertThat(titled.slides())
        .extracting(PassageLayoutTest::title)
        .containsExactly("JOHN 3:16, 18");
  }

  @Test
  void aContinuousRangeHasAnEnDashInTheLineAndAHyphenInTheTitle() throws LayoutException {
    Passage john = passage("John 3:16-18", "a", "b", "c");

    assertThat(text(layout(LayoutKind.PASSAGE, Optional.of("x"), john).slides().getFirst()))
        .endsWith("\n\u2014John 3:16\u201318");
    assertThat(title(layout(LayoutKind.REFERENCE_PASSAGE, Optional.empty(), john).slides().get(0)))
        .isEqualTo("JOHN 3:16-18");
  }

  @Test
  void aPieceAcrossChaptersWithAGapUsesTheListFormInThatChapter() throws LayoutException {
    Passage genesis =
        new Passage(
            "Genesis 1:30-2:3, 5",
            "Genesis 1:30\u20132:3, 5",
            List.of(range(1, 1, 30, 2, 3), range(1, 2, 5, 2, 5)),
            List.of(
                new Verse(1, 30, "a"),
                new Verse(1, 31, "b"),
                new Verse(2, 1, "c"),
                new Verse(2, 2, "d"),
                new Verse(2, 3, "e"),
                new Verse(2, 5, "f")));

    PlannedRow passage = layout(LayoutKind.PASSAGE, Optional.of("x"), genesis);
    PlannedRow titled = layout(LayoutKind.REFERENCE_PASSAGE, Optional.empty(), genesis);

    assertThat(passage.slides())
        .extracting(PassageLayoutTest::text)
        .containsExactly(
            "30\ta\n31\tb\n\n\u2014Genesis 1:30\u201331",
            "1\tc\n2\td\n3\te\n5\tf\n\n\u2014Genesis 2:1\u20133, 5");
    assertThat(titled.slides())
        .extracting(PassageLayoutTest::title)
        .containsExactly("GENESIS 1:30-31", "GENESIS 2:1-3, 5");
  }

  @Test
  void aChapterWithAVerseTheEsvOmitsIsStillOneContinuousRange() throws LayoutException {
    List<Verse> verses = new ArrayList<>(verses(18, 1, 10));
    verses.addAll(verses(18, 12, 24));
    Passage matthew =
        new Passage("Matthew 18", "Matthew 18", List.of(range(40, 18, 1, 18, 35)), verses);

    PlannedRow passage = layout(LayoutKind.PASSAGE, Optional.of("x"), matthew);
    PlannedRow titled = layout(LayoutKind.REFERENCE_PASSAGE, Optional.empty(), matthew);

    assertThat(text(passage.slides().getLast())).endsWith("\n\u2014Matthew 18:1\u201335");
    assertThat(titled.slides())
        .extracting(PassageLayoutTest::title)
        .containsOnly("MATTHEW 18:1-35");
  }

  @Test
  void aPieceWhoseVersesTheEsvAllOmitsStopsTheRowWithThePlainReason() {
    Passage omitted =
        new Passage(
            "Matthew 18:11",
            "Matthew 18:10\u201312",
            List.of(range(40, 18, 11, 18, 11)),
            List.of(new Verse(18, 10, "a"), new Verse(18, 12, "b")));

    assertThatThrownBy(() -> layout(LayoutKind.PASSAGE, Optional.of("x"), omitted))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(LayoutException.Reason.ESV_OMITS);
              assertThat(e.detail()).isEmpty();
            })
        .hasMessage("The ESV leaves out 'Matthew 18:11'. Choose another verse.");
  }

  @Test
  void aPieceThatRunsFromOneBookIntoTheNextStopsTheRowBeforeTheLeavesOutCheck() {
    // Q22: ESV parses "Genesis 50-Exodus 1" as one range from Genesis 50:1 to Exodus 1:22.
    Passage crossing =
        new Passage(
            "Genesis 50-Exodus 1",
            "Genesis 50\u2013Exodus 1",
            List.of(range(1, 50, 1, 50, 26), new VerseRange(1_050_026, 2_001_022)),
            List.of(new Verse(50, 26, "a"), new Verse(1, 1, "b")));
    Passage oneRange =
        new Passage(
            "Genesis 50-Exodus 1",
            "Genesis 50\u2013Exodus 1",
            List.of(new VerseRange(1_050_001, 2_001_022)),
            List.of(new Verse(50, 1, "a"), new Verse(1, 1, "b")));

    for (Passage piece : List.of(crossing, oneRange)) {
      assertThatThrownBy(() -> layout(LayoutKind.PASSAGE, Optional.of("x"), piece))
          .isInstanceOfSatisfying(
              LayoutException.class,
              e -> {
                assertThat(e.reason()).isEqualTo(LayoutException.Reason.CROSSES_BOOKS);
                assertThat(e.detail()).isEmpty();
              })
          .hasMessage(
              "A passage can't run from one book into the next. Split it with ';' (for example"
                  + " 'Genesis 50; Exodus 1').");
    }
  }

  @Test
  void twoPiecesFromTwoBooksSplitWithASemicolonAreEachLaidOutWithTheirOwnReference()
      throws LayoutException {
    Passage genesis =
        new Passage(
            "Genesis 50:26",
            "Genesis 50:26",
            List.of(range(1, 50, 26, 50, 26)),
            List.of(new Verse(50, 26, "a")));
    Passage exodus =
        new Passage(
            "Exodus 1:1",
            "Exodus 1:1",
            List.of(range(2, 1, 1, 1, 1)),
            List.of(new Verse(1, 1, "b")));

    PlannedRow row = layout(templateHolding(10), genesis, exodus);

    assertThat(row.slides())
        .extracting(slide -> text(slide).substring(text(slide).lastIndexOf('\n') + 1))
        .containsExactly("\u2014Genesis 50:26", "\u2014Exodus 1:1");
  }

  @Test
  void aClearedTitleIsWrittenEmptyOnEverySlideAndTheReferencesStay() throws LayoutException {
    List<Verse> verses = new ArrayList<>(verses(1, 1, 31));
    verses.addAll(verses(2, 1, 25));
    Passage genesis =
        new Passage("Genesis 1-2", "Genesis 1\u20132", List.of(range(1, 1, 1, 2, 25)), verses);

    PlannedRow row = layout(LayoutKind.PASSAGE, Optional.of(""), genesis);

    assertThat(row.slides()).extracting(PassageLayoutTest::title).containsOnly("");
    assertThat(row.slides()).allMatch(slide -> text(slide).contains("\n\u2014Genesis "));
  }

  // Titles fitted by the title rules (plan Step 7; BR6.2).

  private PlannedRow layoutWithTitleBox(
      LayoutKind kind, Optional<String> title, double titleWidth, Passage... pieces)
      throws LayoutException {
    TemplateInfo template =
        template(
            new Placeholder("{Text}", Optional.of(new BoxSize(WIDTH, 40 * line, SIZE)), GOTHIC),
            titleWidth);
    return new PassageLayout(measurer, settings, fonts)
        .layout(ROW, kind, TAG, title, SCALE, List.of(pieces), template);
  }

  @Test
  void aTitleThatFitsOnOneLineHasNoSmallSize() throws LayoutException {
    PlannedRow row =
        layoutWithTitleBox(
            LayoutKind.PASSAGE, Optional.of("Offering"), WIDTH, passage("Ps 1:1", "a"));

    assertThat(row.slides().getFirst().titleSize()).isEmpty();
    assertThat(row.slides().getFirst().textBoxTopShift()).isZero();
  }

  @Test
  void aTwoLineTitleIsWrittenAtTheSmallSizeOnEverySlideAndTextDoesNotMove() throws LayoutException {
    double box =
        Math.max(
                measurer.width(FAMILY, "BIBLE VERSE", TITLE_SMALL),
                measurer.width(FAMILY, "MEMORIZATION", TITLE_SMALL))
            + 1;
    assertThat(measurer.width(FAMILY, "BIBLE VERSE MEMORIZATION", TITLE_SIZE)).isGreaterThan(box);
    List<Verse> verses = new ArrayList<>(verses(1, 1, 31));
    verses.addAll(verses(2, 1, 25));
    Passage genesis =
        new Passage("Genesis 1-2", "Genesis 1\u20132", List.of(range(1, 1, 1, 2, 25)), verses);

    PlannedRow row =
        layoutWithTitleBox(
            LayoutKind.PASSAGE, Optional.of("Bible Verse Memorization"), box, genesis);

    assertThat(row.slides()).hasSize(2);
    for (PlannedSlide slide : row.slides()) {
      assertThat(title(slide)).isEqualTo("BIBLE VERSE MEMORIZATION");
      assertThat(slide.titleSize()).hasValue(TITLE_SMALL);
      assertThat(slide.textBoxTopShift()).isZero();
    }
  }

  @Test
  void aReferenceTitleTooLongForTwoLinesIsCutWithAnEllipsis() throws LayoutException {
    double box = measurer.width(FAMILY, "GENESIS", TITLE_SMALL) + 1;
    // Every other verse of Genesis 2:1-23, so ESV's reference lists twelve verses.
    List<VerseRange> ranges = new ArrayList<>();
    List<Verse> verses = new ArrayList<>();
    for (int v = 1; v <= 23; v += 2) {
      ranges.add(range(1, 2, v, 2, v));
      verses.add(new Verse(2, v, "x"));
    }
    String canonical = "Genesis 2:1, 3, 5, 7, 9, 11, 13, 15, 17, 19, 21, 23";
    assertThat(measurer.wrap(FAMILY, canonical.toUpperCase(Locale.ROOT), TITLE_SMALL, box))
        .hasSizeGreaterThan(2);
    Passage genesis = new Passage(canonical, canonical, ranges, verses);

    PlannedRow row =
        layoutWithTitleBox(LayoutKind.REFERENCE_PASSAGE, Optional.empty(), box, genesis);

    String cut = title(row.slides().getFirst());
    assertThat(cut).startsWith("GENESIS 2:1,").endsWith("\u2026");
    assertThat(measurer.wrap(FAMILY, cut, TITLE_SMALL, box)).hasSizeLessThanOrEqualTo(2);
    assertThat(row.slides())
        .allMatch(slide -> slide.titleSize().equals(OptionalDouble.of(TITLE_SMALL)));
  }

  @Test
  void theOpeningPassageHasNoTitle() throws LayoutException {
    PlannedRow row = layout(LayoutKind.PASSAGE, Optional.empty(), passage("Ps 1:1", "a"));

    assertThat(row.slides().getFirst().replacements()).containsOnlyKeys("{Text}");
  }
}
