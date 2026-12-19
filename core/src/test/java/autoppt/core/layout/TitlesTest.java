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
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * The title rules (plan Step 7; BR6.1, BR6.2, Q1 C): capitals with {@code Locale.ROOT}; one line at
 * the template size, else two at titleSmallSize, else cut at a whole word with "…". Only the width
 * is measured, with sideInset and widthScale. The sermon title is never measured.
 */
class TitlesTest {

  private static final String FAMILY = TextMeasurer.BUNDLED_FAMILY;
  private static final double SIZE = 40;
  private static final double SMALL = 32;
  private static final String TAG = "autoppt:title-text 2";

  private final TextMeasurer measurer = TextMeasurer.bundled();

  private static LayoutSettings settings(double sideInset, Optional<Double> titleSmallSize) {
    return new LayoutSettings(
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.empty(),
        Optional.of(sideInset),
        Optional.empty(),
        Optional.empty(),
        titleSmallSize,
        Optional.empty(),
        Optional.empty(),
        Optional.empty());
  }

  private static FontMap fonts(double widthScale) {
    return new FontMap(
        Map.of("Century Gothic", FAMILY),
        Map.of("Century Gothic", new FontMetrics(Optional.empty(), Optional.of(widthScale))));
  }

  private Titles titles() {
    return new Titles(measurer, settings(0, Optional.of(SMALL)), fonts(1.0));
  }

  /** A slide whose {Title} box is {@code width} wide, at the template size; no height is needed. */
  private static TemplateSlide slide(String tag, double width) {
    Placeholder title =
        new Placeholder(
            "{Title}", Optional.of(new BoxSize(width, 1, SIZE)), Optional.of("Century Gothic"));
    return new TemplateSlide("s", List.of(tag), List.of(title), Set.of());
  }

  private double width(String text, double size) {
    return measurer.width(FAMILY, text, size);
  }

  @Test
  void aTitleThatFitsOnOneLineIsInCapitalsAtTheTemplateSize() throws LayoutException {
    Title title = titles().fit("Monthly Scripture", slide(TAG, width("MONTHLY SCRIPTURE", SIZE)));

    assertThat(title.text()).isEqualTo("MONTHLY SCRIPTURE");
    assertThat(title.size()).isEmpty();
  }

  @Test
  void aTitleTooWideForOneLineIsWrittenOnTwoAtTheSmallSize() throws LayoutException {
    String text = "BIBLE VERSE MEMORIZATION";
    double box = Math.max(width("BIBLE VERSE", SMALL), width("MEMORIZATION", SMALL)) + 1;
    assertThat(box).isLessThan(width(text, SIZE));

    Title title = titles().fit("Bible Verse Memorization", slide(TAG, box));

    assertThat(title.text()).isEqualTo(text);
    assertThat(title.size()).hasValue(SMALL);
  }

  @Test
  void aTitleThatDoesNotFitOnTwoLinesIsCutAtTheLastWholeWordThatFits() throws LayoutException {
    double box = width("ONE TWO", SMALL) + 1;

    String full = "ONE TWO THREE FOUR FIVE SIX";

    Title title = titles().fit("one two three four five six", slide(TAG, box));

    assertThat(title.text()).endsWith("\u2026");
    assertThat(title.size()).hasValue(SMALL);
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

    Title title = titles().fit("abcdefghijklmnop", slide(TAG, box));

    assertThat(title.text()).endsWith("\u2026").startsWith("ABC");
    assertThat(measurer.wrap(FAMILY, title.text(), SMALL, box)).hasSizeLessThanOrEqualTo(2);
  }

  @Test
  void textWithNoUpperCaseAndDigitsAreUnchanged() throws LayoutException {
    TemplateSlide wide = slide(TAG, 2000);

    assertThat(titles().fit("\u672C\u6708\u91D1\u53E5", wide).text())
        .isEqualTo("\u672C\u6708\u91D1\u53E5");
    assertThat(titles().fit("2026", wide).text()).isEqualTo("2026");
    assertThat(titles().fit("", wide)).isEqualTo(new Title("", java.util.OptionalDouble.empty()));
  }

  @Test
  void theCapitalsDoNotDependOnTheComputersLanguage() throws LayoutException {
    Locale before = Locale.getDefault();
    try {
      Locale.setDefault(Locale.forLanguageTag("tr-TR"));

      assertThat(titles().fit("prayer of confession", slide(TAG, 2000)).text())
          .isEqualTo("PRAYER OF CONFESSION");
    } finally {
      Locale.setDefault(before);
    }
  }

  @Test
  void theSideInsetAndTheWidthScaleNarrowTheTitleWidth() throws LayoutException {
    String text = "MONTHLY SCRIPTURE";
    TemplateSlide exact = slide(TAG, width(text, SIZE) + 2);

    Title plain = titles().fit(text, exact);
    Title inset =
        new Titles(measurer, settings(5, Optional.of(SMALL)), fonts(1.0)).fit(text, exact);
    Title scaled =
        new Titles(measurer, settings(0, Optional.of(SMALL)), fonts(1.1)).fit(text, exact);

    assertThat(plain.size()).isEmpty();
    assertThat(inset.size()).hasValue(SMALL);
    assertThat(scaled.size()).hasValue(SMALL);
  }

  @Test
  void theSermonTitleIsNeverMeasuredSoItIsNeitherSmallNorCut() throws LayoutException {
    String sermon = "the long sermon title that would never fit in a narrow box on two lines";

    Title title = titles().fit(sermon, slide("autoppt:title-text 13", 50));

    assertThat(title.text()).isEqualTo(sermon.toUpperCase(Locale.ROOT));
    assertThat(title.size()).isEmpty();
  }

  @Test
  void aMeasuredCounterCountsInTheFitButIsNotPartOfTheText() throws LayoutException {
    String text = "AMAZING GRACE";
    TemplateSlide exact = slide(TAG, width(text, SIZE) + 1);

    Title bare = titles().fit("Amazing Grace", exact);
    Title counted = titles().fit("Amazing Grace", " (9/9)", exact);

    assertThat(bare).isEqualTo(new Title(text, java.util.OptionalDouble.empty()));
    assertThat(counted).isEqualTo(new Title(text, java.util.OptionalDouble.of(SMALL)));
  }

  @Test
  void aTwoLineTitleWithNoSmallSizeOrNoTitleBoxCannotBeMeasured() {
    Titles noSmall = new Titles(measurer, settings(0, Optional.empty()), fonts(1.0));
    TemplateSlide noTitle = new TemplateSlide("s", List.of(TAG), List.of(), Set.of());

    assertThatThrownBy(() -> noSmall.fit("a long title here", slide(TAG, 60)))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e -> {
              assertThat(e.reason()).isEqualTo(LayoutException.Reason.BOX_SIZE_MISSING);
              assertThat(e.detail()).isEqualTo("missing=titleSmallSize");
            })
        .hasMessage("Couldn't measure the slide. Ask the developer.");
    assertThatThrownBy(() -> titles().fit("x", noTitle))
        .isInstanceOfSatisfying(
            LayoutException.class,
            e ->
                assertThat(e.reason()).isEqualTo(LayoutException.Reason.TITLE_PLACEHOLDER_MISSING));
  }
}
