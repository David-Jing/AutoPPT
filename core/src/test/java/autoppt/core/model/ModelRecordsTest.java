package autoppt.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * The checks of the shared model records U3 changes (plan Step 4): {@link Verse#chapter}, {@link
 * Passage#parsedRanges}, {@link PlannedSlide}'s title size and text box shift, and {@link
 * Style.BulletList}.
 */
class ModelRecordsTest {

  private static PlannedSlide slide(OptionalDouble titleSize, double textBoxTopShift) {
    return new PlannedSlide(
        "autoppt:hymn-background",
        OptionalInt.of(0),
        Map.of("{Title}", "HYMN"),
        List.of(),
        "",
        titleSize,
        textBoxTopShift);
  }

  @Test
  void aPlannedSlideKeepsItsTitleSizeAndTextBoxShift() {
    PlannedSlide slide = slide(OptionalDouble.of(32), 40.5);

    assertThat(slide.titleSize()).hasValue(32);
    assertThat(slide.textBoxTopShift()).isEqualTo(40.5);
    assertThat(slide(OptionalDouble.empty(), 0).textBoxTopShift()).isZero();
  }

  @Test
  void aNegativeOrNotANumberTextBoxShiftIsRefused() {
    assertThatThrownBy(() -> slide(OptionalDouble.empty(), -0.1))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> slide(OptionalDouble.empty(), Double.NaN))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> slide(OptionalDouble.empty(), Double.POSITIVE_INFINITY))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aBulletLevelBelowZeroIsRefused() {
    assertThat(new Style.BulletList(0, 18, 0).level()).isZero();
    assertThatThrownBy(() -> new Style.BulletList(-1, 18, 0))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aVerseChapterBelowOneIsRefused() {
    assertThat(new Verse(1, 1, "In the beginning").chapter()).isEqualTo(1);
    assertThatThrownBy(() -> new Verse(0, 1, "a")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aVerseRangeEndingBeforeItStartsIsRefused() {
    assertThat(new VerseRange(40018011, 40018011).last()).isEqualTo(40018011);
    assertThatThrownBy(() -> new VerseRange(1002003, 1002001))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new VerseRange(0, 1001001))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aPassageKeepsACopyOfItsParsedRanges() {
    List<VerseRange> ranges = new ArrayList<>(List.of(new VerseRange(43003016, 43003016)));
    Passage passage =
        new Passage("John 3:16", "John 3:16", ranges, List.of(new Verse(3, 16, "For God")));

    ranges.add(new VerseRange(43003018, 43003018));

    assertThat(passage.parsedRanges()).containsExactly(new VerseRange(43003016, 43003016));
    assertThatThrownBy(() -> passage.parsedRanges().clear())
        .isInstanceOf(UnsupportedOperationException.class);
  }
}
