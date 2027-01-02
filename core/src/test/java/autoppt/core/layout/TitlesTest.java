package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.config.FontMap;
import autoppt.core.config.FontMetrics;
import autoppt.core.config.LayoutSettings;
import autoppt.core.layout.Titles.Title;
import autoppt.core.model.BoxSize;
import autoppt.core.model.Placeholder;
import autoppt.core.model.TemplateSlide;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The title rules: capitals with {@code Locale.ROOT}; one line at the template size, else two lines
 * at the small size (the {Title} box's size times the type's titleSmallScale, rounded down), broken
 * at titleSplit when one line would hold it, else cut at a whole word with "…". Only the width is
 * measured, with sideInset and widthScale. The sermon title is never measured: its caller, which
 * knows it by its layout kind, asks for it unmeasured.
 */
class TitlesTest {

  private static final String FAMILY = TextMeasurer.BUNDLED_FAMILY;
  private static final double SIZE = 45;
  private static final OptionalDouble SCALE = OptionalDouble.of(0.9);
  private static final double SMALL = 40;
  private static final String BREAK = "\u000B";
  private static final String TAG = "autoppt:title-text 2";

  private final TextMeasurer measurer = TextMeasurer.bundled();

  private static LayoutSettings settings(double sideInset) {
    return new LayoutSettings(
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.of(sideInset),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.of(0.7));
  }

  private static FontMap fonts(double widthScale) {
    return new FontMap(
        Map.of("Century Gothic", FAMILY),
        Map.of("Century Gothic", new FontMetrics(Optional.empty(), Optional.of(widthScale))));
  }

  private Titles titles() {
    return new Titles(measurer, settings(0), fonts(1.0));
  }

  /** A slide whose {Title} box is {@code width} wide, at the template size; no height is needed. */
  private static TemplateSlide slide(String tag, double width) {
    return slide(tag, width, SIZE);
  }

  private static TemplateSlide slide(String tag, double width, double size) {
    Placeholder title =
        new Placeholder(
            "{Title}", Optional.of(new BoxSize(width, 1, size)), Optional.of("Century Gothic"));
    return new TemplateSlide("s", List.of(tag), List.of(title), Set.of());
  }

  private double width(String text, double size) {
    return measurer.width(FAMILY, text, size);
  }

  @Test
  void aTitleThatFitsOnOneLineIsInCapitalsAtTheTemplateSize() throws LayoutException {
    Title title =
        titles().fit("Monthly Scripture", SCALE, slide(TAG, width("MONTHLY SCRIPTURE", SIZE)));

    assertThat(title.text()).isEqualTo("MONTHLY SCRIPTURE");
    assertThat(title.size()).isEmpty();
  }

  @Test
  void aTitleTooWideForOneLineIsWrittenOnTwoAtTheSmallSize() throws LayoutException {
    String text = "BIBLE VERSE MEMORIZATION";
    double box = Math.max(width("BIBLE VERSE", SMALL), width("MEMORIZATION", SMALL)) + 1;
    assertThat(box).isLessThan(width(text, SIZE));

    Title title = titles().fit("Bible Verse Memorization", SCALE, slide(TAG, box));

    // It wraps at the small size, so Slides wraps it: no break is written.
    assertThat(title.text()).isEqualTo(text);
    assertThat(title.size()).hasValue(SMALL);
    assertThat(title.twoLines()).isTrue();
  }

  /** A box that holds {@code shown} on one line at the small size, and not at the template size. */
  private TemplateSlide oneLineWhenSmall(String shown) {
    double box = width(shown, SMALL) + 1;
    assertThat(box).isLessThan(width(shown, SIZE));
    return slide(TAG, box);
  }

  @Test
  void aTitleThatWouldFitOneLineWhenSmallIsSplitAtTheFirstSpaceAtOrPastTitleSplit()
      throws LayoutException {
    String counter = " (5/5)";
    String full = "COME THOU FOUNT OF EVERY BLESSING TUNE MY HEART";

    Title title =
        titles()
            .fit(
                "Come thou fount of every blessing tune my heart",
                counter,
                SCALE,
                oneLineWhenSmall(full + counter));

    // The counter is added by the caller, after the second line.
    assertThat(title.text())
        .isEqualTo("COME THOU FOUNT OF EVERY BLESSING TUNE" + BREAK + "MY HEART");
    assertThat(title.size()).hasValue(SMALL);
    assertThat(title.twoLines()).isTrue();
    double target = 0.7 * width(full + counter, SMALL);
    assertThat(width("COME THOU FOUNT OF EVERY BLESSING TUNE", SMALL))
        .isGreaterThanOrEqualTo(target);
    assertThat(width("COME THOU FOUNT OF EVERY BLESSING", SMALL)).isLessThan(target);
  }

  @Test
  void whenNoSpaceReachesTitleSplitTheLastSpaceIsUsed() throws LayoutException {
    String full = "BIBLE VERSE MEMORIZATION";
    assertThat(width("BIBLE VERSE", SMALL)).isLessThan(0.7 * width(full, SMALL));

    Title title = titles().fit("Bible Verse Memorization", SCALE, oneLineWhenSmall(full));

    assertThat(title.text()).isEqualTo("BIBLE VERSE" + BREAK + "MEMORIZATION");
  }

  @Test
  void aOneWordTitleThatFitsOneLineWhenSmallStaysOnOneLine() throws LayoutException {
    Title bare = titles().fit("Memorization", SCALE, oneLineWhenSmall("MEMORIZATION"));
    // The counter is never put on a line by itself.
    Title counted = titles().fit("Hosanna", " (5/5)", SCALE, oneLineWhenSmall("HOSANNA (5/5)"));

    assertThat(bare).isEqualTo(new Title("MEMORIZATION", OptionalDouble.of(SMALL), false));
    assertThat(counted).isEqualTo(new Title("HOSANNA", OptionalDouble.of(SMALL), false));
  }

  @Test
  void theSmallSizeIsTheBoxsOwnSizeTimesTheScaleRoundedDownToAWholePoint() throws LayoutException {
    // The template's {Title} sizes differ by slide (72, 45 and 40 pt).
    String text = "SUNDAY WORSHIP SERVICE";

    assertThat(titles().fit(text, SCALE, slide(TAG, width("SUNDAY WORSHIP", 72), 72)).size())
        .hasValue(64);
    assertThat(titles().fit(text, SCALE, slide(TAG, width("SUNDAY WORSHIP", 45), 45)).size())
        .hasValue(40);
    assertThat(titles().fit(text, SCALE, slide(TAG, width("SUNDAY WORSHIP", 40), 40)).size())
        .hasValue(36);
    assertThat(
            titles()
                .fit(text, OptionalDouble.of(0.75), slide(TAG, width("SUNDAY WORSHIP", 45), 45))
                .size())
        .hasValue(33);
  }

  @Test
  void aTitleThatDoesNotFitOnTwoLinesIsCutAtTheLastWholeWordThatFits() throws LayoutException {
    double box = width("ONE TWO", SMALL) + 1;

    String full = "ONE TWO THREE FOUR FIVE SIX";

    Title title = titles().fit("one two three four five six", SCALE, slide(TAG, box));

    assertThat(title.text()).endsWith("\u2026").doesNotContain(BREAK);
    assertThat(title.size()).hasValue(SMALL);
    assertThat(title.twoLines()).isTrue();
    String kept = title.text().substring(0, title.text().length() - 1);
    assertThat(full).startsWith(kept + " ");
    assertThat(kept).startsWith("ONE TWO");
    assertThat(measurer.wrap(FAMILY, title.text(), SMALL, box)).hasSizeLessThanOrEqualTo(2);
    // One more whole word would not fit on 2 lines.
    int nextSpace = full.indexOf(' ', kept.length() + 1);
    String next = nextSpace < 0 ? full : full.substring(0, nextSpace);
    assertThat(measurer.wrap(FAMILY, next + "\u2026", SMALL, box)).hasSizeGreaterThan(2);
  }

  @Test
  void aSingleWordTooWideForTwoLinesIsCutInsideTheWord() throws LayoutException {
    double box = width("ABCD", SMALL) + 1;

    Title title = titles().fit("abcdefghijklmnop", SCALE, slide(TAG, box));

    assertThat(title.text()).endsWith("\u2026").startsWith("ABC");
    assertThat(measurer.wrap(FAMILY, title.text(), SMALL, box)).hasSizeLessThanOrEqualTo(2);
  }

  @Test
  void textWithNoUpperCaseAndDigitsAreUnchanged() throws LayoutException {
    TemplateSlide wide = slide(TAG, 2000);

    assertThat(titles().fit("\u672C\u6708\u91D1\u53E5", SCALE, wide).text())
        .isEqualTo("\u672C\u6708\u91D1\u53E5");
    assertThat(titles().fit("2026", SCALE, wide).text()).isEqualTo("2026");
    assertThat(titles().fit("", SCALE, wide))
        .isEqualTo(new Title("", OptionalDouble.empty(), false));
  }

  @Test
  void theCapitalsDoNotDependOnTheComputersLanguage() throws LayoutException {
    Locale before = Locale.getDefault();
    try {
      Locale.setDefault(Locale.forLanguageTag("tr-TR"));

      assertThat(titles().fit("prayer of confession", SCALE, slide(TAG, 2000)).text())
          .isEqualTo("PRAYER OF CONFESSION");
    } finally {
      Locale.setDefault(before);
    }
  }

  @Test
  void theSideInsetAndTheWidthScaleNarrowTheTitleWidth() throws LayoutException {
    String text = "MONTHLY SCRIPTURE";
    TemplateSlide exact = slide(TAG, width(text, SIZE) + 2);

    Title plain = titles().fit(text, SCALE, exact);
    Title inset = new Titles(measurer, settings(5), fonts(1.0)).fit(text, SCALE, exact);
    Title scaled = new Titles(measurer, settings(0), fonts(1.1)).fit(text, SCALE, exact);

    assertThat(plain.size()).isEmpty();
    assertThat(inset.size()).hasValue(SMALL);
    assertThat(scaled.size()).hasValue(SMALL);
  }

  @Test
  void theSermonTitleIsNeverMeasuredSoItIsNeitherSmallNorCut() {
    // The Sermon Header is known by its layout kind, so its caller asks for the title unmeasured.
    String sermon = "  the long sermon title that would never fit in a narrow box on two lines ";

    Title title = titles().unmeasured(sermon);

    assertThat(title.text()).isEqualTo(sermon.strip().toUpperCase(Locale.ROOT));
    assertThat(title.size()).isEmpty();
  }

  @Test
  void aSlideTaggedTitleText13IsMeasuredLikeAnyOtherSinceTheTagNoLongerMarksTheSermonHeader()
      throws LayoutException {
    String text = "BIBLE VERSE MEMORIZATION";
    double box = Math.max(width("BIBLE VERSE", SMALL), width("MEMORIZATION", SMALL)) + 1;

    Title title =
        titles().fit("Bible Verse Memorization", SCALE, slide("autoppt:title-text 13", box));

    assertThat(title.text()).isEqualTo(text);
    assertThat(title.size()).hasValue(SMALL);
  }

  @Test
  void aMeasuredCounterCountsInTheFitButIsNotPartOfTheText() throws LayoutException {
    String text = "AMAZING GRACE";
    TemplateSlide exact = slide(TAG, width(text, SIZE) + 1);

    Title bare = titles().fit("Amazing Grace", SCALE, exact);
    Title counted = titles().fit("Amazing Grace", " (9/9)", SCALE, exact);

    assertThat(bare).isEqualTo(new Title(text, OptionalDouble.empty(), false));
    assertThat(counted).isEqualTo(new Title(text, OptionalDouble.of(SMALL), true));
  }

  @Test
  void aTwoLineTitleWithNoSmallScaleOrNoTitleBoxCannotBeMeasured() {
    TemplateSlide noTitle = new TemplateSlide("s", List.of(TAG), List.of(), Set.of());

    assertThatThrownBy(
            () -> titles().fit("a long title here", OptionalDouble.empty(), slide(TAG, 60)))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);
              assertThat(e.detail()).isEqualTo("missing=titleSmallScale");
            })
        .hasMessage("Couldn't measure the slide. Ask the developer.");
    assertThatThrownBy(() -> titles().fit("x", SCALE, noTitle))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e ->
                assertThat(e.reason()).isEqualTo(LayoutException.Reason.TITLE_PLACEHOLDER_MISSING));
  }

  @Test
  void aScaleSoSmallThatTheSizeRoundsDownToNothingCannotBeMeasured() {
    assertThatThrownBy(
            () -> titles().fit("a long title here", OptionalDouble.of(0.01), slide(TAG, 60)))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_TOO_SMALL));
  }
}
