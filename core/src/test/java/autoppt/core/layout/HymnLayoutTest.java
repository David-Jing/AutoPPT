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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The hymn layout (plan Step 8; W2, BR4.1 to BR4.7, BR6.2): blocks in arrangement order as written,
 * a lyric line too wide split at punctuation or the middle, the title measured once with " (9/9)",
 * a 2-line title moving the top of {Text} down, the counter, and one background per hymn.
 */
class HymnLayoutTest {

  private static final String TAG = "autoppt:hymn-background";
  private static final String FAMILY = TextMeasurer.BUNDLED_FAMILY;
  private static final RowId ROW = new RowId("h1");
  private static final double SIZE = 28;
  private static final double TITLE_SIZE = 40;
  private static final double SMALL = 32;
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
        Optional.of(SMALL),
        Optional.of(0.4),
        Optional.of(0.8),
        Optional.empty());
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

  private static Hymn hymn(String title, List<String> arrangement, HymnBlock... blocks) {
    return new Hymn(
        "id",
        title,
        "en",
        List.of(),
        arrangement,
        List.of(blocks),
        Optional.empty(),
        Optional.empty(),
        "sha");
  }

  private static HymnBlock block(String header, String... lines) {
    return new HymnBlock(header, List.of(lines));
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
                ROW,
                TAG,
                hymn("Amazing Grace", List.of(), block("[v1]", "a", "b")),
                template(WIDE, 10, WIDE));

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
    assertThat(width(bare + " (9/9)", TITLE_SIZE)).isGreaterThan(titleBox);
    // Four lines fit the {Text} box, but not once it loses one 40 pt title line.
    Hymn hymn =
        hymn(
            "O Love That Will Not Let Me Go",
            List.of(),
            block("[v1]", "a", "b"),
            block("[v2]", "c", "d"));

    PlannedRow row = layout(1).layout(ROW, TAG, hymn, template(WIDE, 4, titleBox));

    assertThat(row.slides())
        .extracting(HymnLayoutTest::title)
        .containsExactly(bare + " (1/2)", bare + " (2/2)");
    assertThat(row.slides()).extracting(HymnLayoutTest::text).containsExactly("a\nb", "c\nd");
    for (PlannedSlide slide : row.slides()) {
      assertThat(slide.titleSize()).hasValue(SMALL);
      assertThat(slide.textBoxTopShift()).isEqualTo(LINE_HEIGHT * SMALL);
    }
  }

  @Test
  void aTitleTooLongForTwoLinesIsCutAndTheCounterFollowsTheEllipsis() throws LayoutException {
    double titleBox = width("LONG TITLE", SMALL) + 1;
    Hymn hymn =
        hymn(
            "Long title that goes on and on",
            List.of(),
            block("[v1]", "a", "b"),
            block("[v2]", "c", "d"));

    // Four lines, less one 40 pt title line, hold two lines: two slides.
    PlannedRow row = layout(1).layout(ROW, TAG, hymn, template(WIDE, 4, titleBox));

    String first = title(row.slides().getFirst());
    assertThat(first).endsWith("\u2026 (1/2)").startsWith("LONG");
    String cut = first.substring(0, first.length() - " (1/2)".length());
    assertThat(measurer.wrap(FAMILY, cut + " (9/9)", SMALL, titleBox)).hasSizeLessThanOrEqualTo(2);
    assertThat(title(row.slides().get(1))).isEqualTo(cut + " (2/2)");
  }

  @Test
  void blocksFollowTheArrangementAsWrittenAndOtherwiseFileOrder() throws LayoutException {
    HymnBlock v1 = block("[v1]", "love");
    HymnBlock chorus = block("[c]", "joy");
    HymnBlock v2 = block("[v2]", "peace");

    PlannedRow arranged =
        layout(1)
            .layout(
                ROW,
                TAG,
                hymn("H", List.of("v1", "c", "v2", "c"), v1, chorus, v2),
                template(WIDE, 10, WIDE));
    PlannedRow fileOrder =
        layout(1).layout(ROW, TAG, hymn("H", List.of(), v1, chorus, v2), template(WIDE, 10, WIDE));

    assertThat(text(arranged.slides().getFirst())).isEqualTo("love\njoy\npeace\njoy");
    assertThat(text(fileOrder.slides().getFirst())).isEqualTo("love\njoy\npeace");
  }

  @Test
  void theBlockGapIsWrittenAboveTheFirstLineOfEachLaterBlockOnASlide() throws LayoutException {
    HymnLayout gapped = new HymnLayout(measurer, settings(10), FONTS, new Random(1));
    Hymn hymn = hymn("H", List.of(), block("[v1]", "a", "b"), block("[v2]", "c"));

    PlannedSlide slide =
        gapped.layout(ROW, TAG, hymn, template(WIDE, 10, WIDE)).slides().getFirst();

    assertThat(text(slide)).isEqualTo("a\nb\nc");
    assertThat(slide.styledRanges())
        .containsExactly(new StyledRange("{Text}", 4, 5, new Style.SpaceAbove(10)));
  }

  @Test
  void theBlockGapIsCountedSoABlockThatFitsOnlyWithoutItMovesOn() throws LayoutException {
    HymnLayout gapped = new HymnLayout(measurer, settings(10), FONTS, new Random(1));
    Hymn hymn = hymn("H", List.of(), block("[v1]", "a", "b"), block("[v2]", "c", "d"));

    PlannedRow row = gapped.layout(ROW, TAG, hymn, template(WIDE, 4, WIDE));

    assertThat(row.slides()).extracting(HymnLayoutTest::text).containsExactly("a\nb", "c\nd");
  }

  @Test
  void aBlockTallerThanTwoSlidesIsSplitEvenlyIntoThreeParts() throws LayoutException {
    String[] lines = new String[10];
    for (int i = 0; i < 10; i++) {
      lines[i] = "l" + i;
    }

    PlannedRow row =
        layout(1)
            .layout(ROW, TAG, hymn("H", List.of(), block("[v1]", lines)), template(WIDE, 4, WIDE));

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
            .layout(ROW, TAG, hymn("H", List.of(), block("[v1]", line)), template(box, 10, WIDE))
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
            .layout(
                ROW, TAG, hymn("H", List.of(), block("[v1]", line, fits)), template(box, 10, WIDE))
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
      Hymn hymn = hymn("H" + i, List.of(), block("[v1]", "a", "b"), block("[v2]", "c", "d"));
      PlannedRow row = run.layout(ROW, TAG, hymn, template);
      assertThat(row.slides()).hasSize(2);
      OptionalInt shared = row.slides().getFirst().backgroundIndex();
      assertThat(row.slides()).allMatch(slide -> slide.backgroundIndex().equals(shared));
      picks.add(shared.getAsInt());
      again.add(
          sameSeed
              .layout(ROW, TAG, hymn, template)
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
    Hymn hymn = hymn("H", List.of(), block("[v1]", "a"));

    assertThatThrownBy(() -> layout(1).layout(ROW, TAG, hymn, template(WIDE, 4, WIDE, 0)))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> assertThat(e.reason()).isEqualTo(LayoutException.Reason.HYMN_BACKGROUND_MISSING))
        .hasMessage("Couldn't measure the slide. Ask the developer.");
  }
}
