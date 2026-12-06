package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.FontMap;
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

  private final TextMeasurer measurer = TextMeasurer.bundled();
  private final double line = measurer.lineHeight(TextMeasurer.BUNDLED_FAMILY, SIZE);
  private final LayoutSettings settings = new LayoutSettings(0, 0, 0, 0, "N/A");
  private final FontMap fonts = new FontMap(Map.of("Century Gothic", TextMeasurer.BUNDLED_FAMILY));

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

  private static Passage passage(String reference, String... verses) {
    List<Verse> list = new java.util.ArrayList<>();
    for (int i = 0; i < verses.length; i++) {
      list.add(new Verse(i + 1, verses[i]));
    }
    return new Passage(reference, reference, list);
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
    LayoutSettings spaced = new LayoutSettings(gap, margin, 0, 0, "N/A");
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
    LayoutSettings inset = new LayoutSettings(0, 0, 10, 0, "N/A");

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
                "Century Gothic Bold", TextMeasurer.BUNDLED_BOLD_FAMILY));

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
        .contains(new StyledRange("{Text}", start, text.length(), new Style.AlignEnd()));
  }

  @Test
  void verseNumberIsSuperscriptAndLineBreaksAreRemoved() throws LayoutException {
    PlannedSlide slide =
        layout(
                templateHolding(4),
                new Passage(
                    "Ps 23:10", "Ps 23:10", List.of(new Verse(10, "The Lord\nis my\r\nshepherd"))))
            .slides()
            .getFirst();

    assertThat(text(slide)).startsWith("10 The Lord is my shepherd\n");
    assertThat(slide.styledRanges())
        .contains(new StyledRange("{Text}", 0, 2, new Style.Superscript()));
  }
}
