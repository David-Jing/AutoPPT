package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutSettings;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBackground;
import autoppt.core.model.HymnBlock;
import autoppt.core.model.Placeholder;
import autoppt.core.model.PlannedRow;
import autoppt.core.model.PlannedSlide;
import autoppt.core.model.RowId;
import autoppt.core.model.Style;
import autoppt.core.model.StyledRange;
import autoppt.core.model.TemplateInfo;
import autoppt.core.model.TemplateSlide;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The hymn layout: blocks in file order as written, a lyric line too wide split at punctuation or
 * the middle, the title measured with the hymn's own counter, a 2-line title moving the top of
 * {Text} down, the counter, and one background per hymn.
 */
class HymnLayoutTest {

  private static final String TAG = "autoppt:hymn-background";
  private static final String FAMILY = TextMeasurer.BUNDLED_FAMILY;
  private static final RowId ROW = new RowId("h1");
  private static final double SIZE = 28;
  private static final double TITLE_SIZE = 45;
  private static final double SMALL = 40;

  /** The hymn type's titleSmallScale: 45 pt times 0.9 gives SMALL. */
  private static final OptionalDouble SCALE = OptionalDouble.of(0.9);

  private static final double LINE_HEIGHT = 1.25;
  private static final double LINE = LINE_HEIGHT * SIZE;
  private static final double WIDE = 2000;
  private static final Optional<String> GOTHIC = Optional.of("Century Gothic");

  private final TextMeasurer measurer = TextMeasurer.bundled();

  private static LayoutSettings settings(double blockGap) {
    return new LayoutSettings(
        Optional.empty(),
        Optional.of(blockGap),
        Optional.empty(),
        Optional.of(0.0),
        Optional.of(0.0),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.of(0.4),
        Optional.of(0.8),
        Optional.empty(),
        Optional.of(0.7));
  }

  private static final FontMap FONTS =
      new FontMap(
          Map.of("Century Gothic", FAMILY),
          Map.of("Century Gothic", new FontMetrics(Optional.of(LINE_HEIGHT), Optional.of(1.0))));

  private HymnLayout layout(long seed) {
    return new HymnLayout(measurer, settings(0), FONTS, new Random(seed));
  }

  /** A template whose hymn slide's {Text} holds {@code lines} lines and has three backgrounds. */
  private static TemplateInfo template(double textWidth, int lines, double titleWidth) {
    return template(textWidth, lines, titleWidth, 3);
  }

  private static TemplateInfo template(
      double textWidth, int lines, double titleWidth, int backgrounds) {
    Placeholder text =
        new Placeholder("{Text}", Optional.of(new BoxSize(textWidth, lines * LINE, SIZE)), GOTHIC);
    Placeholder title =
        new Placeholder("{Title}", Optional.of(new BoxSize(titleWidth, 60, TITLE_SIZE)), GOTHIC);
    TemplateSlide slide = new TemplateSlide("bg0", List.of(TAG), List.of(text, title), Set.of());
    List<HymnBackground> pool = new ArrayList<>();
    for (int i = 0; i < backgrounds; i++) {
      pool.add(new HymnBackground(i, "bg" + i));
    }
    return new TemplateInfo("t", List.of(slide), List.of(), pool);
  }

  private static Hymn hymn(String title, HymnBlock... blocks) {
    return new Hymn(
        "id", title, "en", List.of(), List.of(blocks), Optional.empty(), Optional.empty(), "sha");
  }

  private static HymnBlock block(String... lines) {
    return new HymnBlock(List.of(lines));
  }

  private static String text(PlannedSlide slide) {
    return slide.replacements().get("{Text}");
  }

  private static String title(PlannedSlide slide) {
    return slide.replacements().get("{Title}");
  }

  private double width(String text, double size) {
    return measurer.width(FAMILY, text, size);
  }

  @Test
  void aOneSlideHymnShowsTheBareTitleInCapitalsAndOneBackground() throws LayoutException {
    PlannedRow row =
        layout(1)
            .layout(
                ROW, TAG, SCALE, hymn("Amazing Grace", block("a", "b")), template(WIDE, 10, WIDE));

    assertThat(row.slides()).hasSize(1);
    PlannedSlide slide = row.slides().getFirst();
    assertThat(title(slide)).isEqualTo("AMAZING GRACE");
    assertThat(text(slide)).isEqualTo("a\nb");
    assertThat(slide.templateTag()).isEqualTo(TAG);
    assertThat(slide.backgroundIndex()).isPresent();
    assertThat(slide.titleSize()).isEmpty();
    assertThat(slide.textBoxTopShift()).isZero();
    assertThat(slide.notes()).isEmpty();
  }

  @Test
  void theWorkedCaseIsTitledOnTwoLinesAndTextLosesOneTitleLineOnEverySlide()
      throws LayoutException {
    String bare = "O LOVE THAT WILL NOT LET ME GO";
    double titleBox = width(bare, TITLE_SIZE) + 1;
    assertThat(width(bare + " (2/2)", SMALL)).isGreaterThan(titleBox);
    // Four lines fit the {Text} box, two once it loses one 40 pt title line, so the three blocks
    // move from two slides to three and the title is measured again with " (3/3)".
    Hymn hymn =
        hymn("O Love That Will Not Let Me Go", block("a", "b"), block("c", "d"), block("e", "f"));

    PlannedRow row = layout(1).layout(ROW, TAG, SCALE, hymn, template(WIDE, 4, titleBox));

    assertThat(row.slides())
        .extracting(HymnLayoutTest::title)
        .containsExactly(bare + " (1/3)", bare + " (2/3)", bare + " (3/3)");
    assertThat(row.slides())
        .extracting(HymnLayoutTest::text)
        .containsExactly("a\nb", "c\nd", "e\nf");
    for (PlannedSlide slide : row.slides()) {
      assertThat(slide.titleSize()).hasValue(SMALL);
      assertThat(slide.textBoxTopShift()).isEqualTo(LINE_HEIGHT * SMALL);
    }
  }

  @Test
  void aOnePageHymnIsMeasuredWithNoCounter() throws LayoutException {
    String bare = "O LOVE THAT WILL NOT LET ME GO";
    double titleBox = width(bare, TITLE_SIZE) + 1;

    PlannedSlide slide =
        layout(1)
            .layout(
                ROW,
                TAG,
                SCALE,
                hymn("O Love That Will Not Let Me Go", block("a", "b")),
                template(WIDE, 4, titleBox))
            .slides()
            .getFirst();

    assertThat(title(slide)).isEqualTo(bare);
    assertThat(slide.titleSize()).isEmpty();
    assertThat(slide.textBoxTopShift()).isZero();
  }

  @Test
  void aHymnOfTenOrMoreSlidesIsMeasuredWithItsWiderCounter() throws LayoutException {
    String bare = "AMAZING GRACE HOW SWEET THE SOUND";
    double titleBox = width(bare + " (9/9)", TITLE_SIZE) + 1;
    assertThat(width(bare + " (10/10)", TITLE_SIZE)).isGreaterThan(titleBox);
    HymnBlock[] blocks = new HymnBlock[10];
    Arrays.fill(blocks, block("a", "b"));

    PlannedRow row =
        layout(1)
            .layout(
                ROW,
                TAG,
                SCALE,
                hymn("Amazing Grace How Sweet The Sound", blocks),
                template(WIDE, 3, titleBox));

    assertThat(row.slides().getFirst().titleSize()).hasValue(SMALL);
  }

  @Test
  void aTitleSplitByTheAppKeepsTheCounterAfterTheSecondLineAndMovesTheTextDown()
      throws LayoutException {
    String bare = "O LOVE THAT WILL NOT LET ME GO";
    double titleBox = width(bare + " (3/3)", SMALL) + 1;
    assertThat(width(bare + " (3/3)", TITLE_SIZE)).isGreaterThan(titleBox);
    Hymn hymn = hymn("O Love That Will Not Let Me Go", block("a", "b", "c"), block("d", "e", "f"));

    PlannedRow row = layout(1).layout(ROW, TAG, SCALE, hymn, template(WIDE, 4, titleBox));

    assertThat(row.slides()).hasSizeGreaterThan(1);
    for (PlannedSlide slide : row.slides()) {
      assertThat(title(slide)).startsWith("O LOVE THAT WILL NOT LET ME\u000BGO (");
      assertThat(slide.titleSize()).hasValue(SMALL);
      assertThat(slide.textBoxTopShift()).isEqualTo(LINE_HEIGHT * SMALL);
    }
  }

  @Test
  void aOneWordTitleOnOneSmallLineLeavesTheTextWhereItIs() throws LayoutException {
    double titleBox = width("HALLELUJAH (2/2)", SMALL) + 1;
    assertThat(width("HALLELUJAH (2/2)", TITLE_SIZE)).isGreaterThan(titleBox);
    Hymn hymn = hymn("Hallelujah", block("a", "b"), block("c", "d"));

    PlannedRow row = layout(1).layout(ROW, TAG, SCALE, hymn, template(WIDE, 3, titleBox));

    assertThat(row.slides())
        .extracting(HymnLayoutTest::title)
        .containsExactly("HALLELUJAH (1/2)", "HALLELUJAH (2/2)");
    for (PlannedSlide slide : row.slides()) {
      assertThat(slide.titleSize()).hasValue(SMALL);
      assertThat(slide.textBoxTopShift()).isZero();
    }
  }

  @Test
  void aTitleTooLongForTwoLinesIsCutAndTheCounterFollowsTheEllipsis() throws LayoutException {
    double titleBox = width("LONG TITLE", SMALL) + 1;
    Hymn hymn = hymn("Long title that goes on and on", block("a", "b"), block("c", "d"));

    // Four lines, less one 40 pt title line, hold two lines: two slides.
    PlannedRow row = layout(1).layout(ROW, TAG, SCALE, hymn, template(WIDE, 4, titleBox));

    String first = title(row.slides().getFirst());
    assertThat(first).endsWith("\u2026 (1/2)").startsWith("LONG");
    String cut = first.substring(0, first.length() - " (1/2)".length());
    assertThat(measurer.wrap(FAMILY, cut + " (2/2)", SMALL, titleBox)).hasSizeLessThanOrEqualTo(2);
    assertThat(title(row.slides().get(1))).isEqualTo(cut + " (2/2)");
  }

  @Test
  void blocksAreShownInFileOrderAndAChorusWrittenTwiceIsShownTwice() throws LayoutException {
    Hymn hymn = hymn("H", block("love"), block("joy (x2)"), block("peace"), block("joy (x2)"));

    PlannedRow row = layout(1).layout(ROW, TAG, SCALE, hymn, template(WIDE, 10, WIDE));

    assertThat(text(row.slides().getFirst())).isEqualTo("love\njoy (x2)\npeace\njoy (x2)");
  }

  @Test
  void theBlockGapIsWrittenAboveTheFirstLineOfEachLaterBlockOnASlide() throws LayoutException {
    HymnLayout gapped = new HymnLayout(measurer, settings(10), FONTS, new Random(1));
    Hymn hymn = hymn("H", block("a", "b"), block("c"));

    PlannedSlide slide =
        gapped.layout(ROW, TAG, SCALE, hymn, template(WIDE, 10, WIDE)).slides().getFirst();

    assertThat(text(slide)).isEqualTo("a\nb\nc");
    assertThat(slide.styledRanges())
        .containsExactly(new StyledRange("{Text}", 4, 5, new Style.SpaceAbove(10)));
  }

  @Test
  void theBlockGapIsCountedSoABlockThatFitsOnlyWithoutItMovesOn() throws LayoutException {
    HymnLayout gapped = new HymnLayout(measurer, settings(10), FONTS, new Random(1));
    Hymn hymn = hymn("H", block("a", "b"), block("c", "d"));

    PlannedRow row = gapped.layout(ROW, TAG, SCALE, hymn, template(WIDE, 4, WIDE));

    assertThat(row.slides()).extracting(HymnLayoutTest::text).containsExactly("a\nb", "c\nd");
  }

  @Test
  void aBlockTallerThanTwoSlidesIsSplitEvenlyIntoThreeParts() throws LayoutException {
    String[] lines = new String[10];
    for (int i = 0; i < 10; i++) {
      lines[i] = "l" + i;
    }

    PlannedRow row =
        layout(1).layout(ROW, TAG, SCALE, hymn("H", block(lines)), template(WIDE, 4, WIDE));

    assertThat(row.slides())
        .extracting(HymnLayoutTest::text)
        .containsExactly("l0\nl1\nl2\nl3", "l4\nl5\nl6", "l7\nl8\nl9");
    assertThat(row.slides())
        .extracting(HymnLayoutTest::title)
        .containsExactly("H (1/3)", "H (2/3)", "H (3/3)");
  }

  @Test
  void aLineTooWideIsSplitAfterPunctuationBetweenTheSplitFractions() throws LayoutException {
    String line = "aaaa bbbb, cccc dddd";
    double box = Math.max(width("aaaa bbbb,", SIZE), width("cccc dddd", SIZE)) + 1;
    assertThat(width(line, SIZE)).isGreaterThan(box);

    PlannedSlide slide =
        layout(1)
            .layout(ROW, TAG, SCALE, hymn("H", block(line)), template(box, 10, WIDE))
            .slides()
            .getFirst();

    assertThat(text(slide)).isEqualTo("aaaa bbbb,\ncccc dddd");
  }

  @Test
  void aLineTooWideWithNoPunctuationInRangeIsSplitAtTheSpaceNearestTheMiddle()
      throws LayoutException {
    String line = "aa, bbbbbbbbbb cccccccccc";
    double box = Math.max(width("aa, bbbbbbbbbb", SIZE), width("cccccccccc", SIZE)) + 1;
    assertThat(width(line, SIZE)).isGreaterThan(box);
    String fits = "short line";

    PlannedSlide slide =
        layout(1)
            .layout(ROW, TAG, SCALE, hymn("H", block(line, fits)), template(box, 10, WIDE))
            .slides()
            .getFirst();

    // The comma at 3 of 25 characters is outside 0.4 to 0.8; a line that fits stays whole.
    assertThat(text(slide)).isEqualTo("aa, bbbbbbbbbb\ncccccccccc\nshort line");
  }

  @Test
  void backgroundsDoNotRepeatInARunUntilThePoolIsUsedThenStartAgain() throws LayoutException {
    TemplateInfo template = template(WIDE, 2, WIDE, 3);
    HymnLayout run = layout(7);
    HymnLayout sameSeed = layout(7);
    List<Integer> picks = new ArrayList<>();
    List<Integer> again = new ArrayList<>();

    for (int i = 0; i < 5; i++) {
      Hymn hymn = hymn("H" + i, block("a", "b"), block("c", "d"));
      PlannedRow row = run.layout(ROW, TAG, SCALE, hymn, template);
      assertThat(row.slides()).hasSize(2);
      OptionalInt shared = row.slides().getFirst().backgroundIndex();
      assertThat(row.slides()).allMatch(slide -> slide.backgroundIndex().equals(shared));
      picks.add(shared.getAsInt());
      again.add(
          sameSeed
              .layout(ROW, TAG, SCALE, hymn, template)
              .slides()
              .getFirst()
              .backgroundIndex()
              .getAsInt());
    }

    assertThat(picks.subList(0, 3)).containsExactlyInAnyOrder(0, 1, 2);
    assertThat(picks.get(3)).isNotEqualTo(picks.get(4));
    assertThat(again).as("the picks come from the injected generator").isEqualTo(picks);
  }

  @Test
  void aTemplateWithNoHymnBackgroundCannotMakeTheHymnRow() {
    Hymn hymn = hymn("H", block("a"));

    assertThatThrownBy(() -> layout(1).layout(ROW, TAG, SCALE, hymn, template(WIDE, 4, WIDE, 0)))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> assertThat(e.reason()).isEqualTo(LayoutException.Reason.HYMN_BACKGROUND_MISSING))
        .hasMessage("Couldn't measure the slide. Ask the developer.");
  }
}
