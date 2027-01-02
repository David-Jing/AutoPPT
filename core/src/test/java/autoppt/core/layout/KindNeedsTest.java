package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.config.SlideType;
import autoppt.core.layout.KindNeeds.Need;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

/**
 * What each layout kind needs on its template slides: which placeholders, which of them the layout
 * measures, and the schedule's role. A tag several types share needs everything each of them needs.
 */
class KindNeedsTest {

  private static final Need MEASURED_TITLE = new Need("{Title}", true, false);
  private static final Need MEASURED_TEXT = new Need("{Text}", true, false);
  private static final Need UNMEASURED_TITLE = new Need("{Title}", false, false);
  private static final Need UNMEASURED_TEXT = new Need("{Text}", false, false);

  private static final String SHARED_TAG = "autoppt:title-text 2";
  private static final String SERMON_TAG = "autoppt:title-text 13";
  private static final String PASSAGE_TAG = "autoppt:title-text 4";
  private static final String OPENING_TAG = "autoppt:opening-passage";

  private static SlideType type(String layoutKind, String... tags) {
    return type(layoutKind, Optional.empty(), tags);
  }

  private static SlideType type(String layoutKind, Optional<String> passageTag, String... tags) {
    return type(layoutKind, passageTag, Optional.of(true), tags);
  }

  private static SlideType type(
      String layoutKind, Optional<String> passageTag, Optional<Boolean> hasTitle, String... tags) {
    return new SlideType(
        layoutKind,
        Optional.empty(),
        List.of(tags),
        layoutKind,
        Optional.empty(),
        Optional.empty(),
        OptionalInt.empty(),
        OptionalDouble.empty(),
        Optional.empty(),
        passageTag,
        hasTitle);
  }

  private static KindNeeds needs(String layoutKind, String tag) {
    return KindNeeds.of(type(layoutKind, tag), tag);
  }

  @Test
  void aPassageSlideAndTheOfferingNeedAMeasuredTitleAndText() {
    for (String tag : List.of(SHARED_TAG, "autoppt:offering")) {
      KindNeeds needs = needs("passage", tag);

      assertThat(needs.placeholders()).containsExactly(MEASURED_TITLE, MEASURED_TEXT);
      assertThat(needs.scheduleRole()).isFalse();
    }
  }

  @Test
  void aPassageWithNoTitleNeedsOnlyAMeasuredText() {
    SlideType opening = type("passage", Optional.empty(), Optional.of(false), OPENING_TAG);

    KindNeeds needs = KindNeeds.of(opening, OPENING_TAG);

    assertThat(needs.placeholders()).containsExactly(MEASURED_TEXT);
    assertThat(needs.scheduleRole()).isFalse();
  }

  @Test
  void aPassageWithATitleNeedsATitleWhateverItsTag() {
    SlideType titled = type("passage", Optional.empty(), Optional.of(true), OPENING_TAG);

    assertThat(KindNeeds.of(titled, OPENING_TAG).placeholders())
        .containsExactly(MEASURED_TITLE, MEASURED_TEXT);
  }

  @Test
  void aPassageWithHasTitleMissingNeedsOnlyAMeasuredText() {
    // SettingsCheck reports the missing hasTitle; the template check asks for no {Title}.
    SlideType unknown = type("passage", Optional.empty(), Optional.empty(), SHARED_TAG);

    assertThat(KindNeeds.of(unknown, SHARED_TAG).placeholders()).containsExactly(MEASURED_TEXT);
  }

  @Test
  void referencePassageTextBlocksQuoteAndHymnNeedAMeasuredTitleAndText() {
    for (String kind : List.of("reference-passage", "text-blocks", "quote", "hymn")) {
      assertThat(needs(kind, SHARED_TAG).placeholders())
          .as(kind)
          .containsExactly(MEASURED_TITLE, MEASURED_TEXT);
    }
  }

  @Test
  void headerAndTitleOnlyMeasureTheTitleButNotTheText() {
    for (String kind : List.of("header", "title-only")) {
      assertThat(needs(kind, SHARED_TAG).placeholders())
          .as(kind)
          .containsExactly(MEASURED_TITLE, UNMEASURED_TEXT);
    }
  }

  @Test
  void theSermonHeaderSlideIsNotMeasuredAndItsPassageSlidesAre() {
    SlideType sermon = type("sermon", Optional.of(PASSAGE_TAG), SERMON_TAG);

    assertThat(KindNeeds.of(sermon, SERMON_TAG).placeholders())
        .containsExactly(UNMEASURED_TITLE, UNMEASURED_TEXT);
    assertThat(KindNeeds.of(sermon, PASSAGE_TAG).placeholders())
        .containsExactly(MEASURED_TITLE, MEASURED_TEXT);
  }

  @Test
  void theScheduleNeedsADateInABoxOrATableCellAndARole() {
    KindNeeds needs = needs("schedule", "autoppt:schedule");

    assertThat(needs.placeholders()).containsExactly(new Need("{Date}", false, true));
    assertThat(needs.scheduleRole()).isTrue();
  }

  @Test
  void staticAndUnknownKindsNeedNothingAndNoKindNeedsAReference() {
    for (String kind : List.of("static", "no-such-kind")) {
      assertThat(needs(kind, SHARED_TAG)).as(kind).isEqualTo(new KindNeeds(List.of(), false));
    }
    for (String kind :
        List.of(
            "passage",
            "reference-passage",
            "header",
            "sermon",
            "text-blocks",
            "quote",
            "title-only",
            "hymn",
            "schedule",
            "static")) {
      assertThat(needs(kind, SHARED_TAG).placeholders())
          .as(kind)
          .extracting(Need::placeholder)
          .doesNotContain("{Reference}");
    }
  }

  @Test
  void aSharedTagNeedsEverythingEachOfItsTypesNeeds() {
    KindNeeds titleOnly = needs("title-only", SHARED_TAG);
    KindNeeds passage = needs("passage", SHARED_TAG);
    KindNeeds schedule = needs("schedule", SHARED_TAG);

    // A measured need wins over one that is not, whichever type comes first.
    assertThat(titleOnly.and(passage).placeholders())
        .containsExactly(MEASURED_TITLE, MEASURED_TEXT);
    assertThat(passage.and(titleOnly)).isEqualTo(titleOnly.and(passage));
    KindNeeds all = titleOnly.and(passage).and(schedule);
    assertThat(all.placeholders())
        .containsExactly(MEASURED_TITLE, MEASURED_TEXT, new Need("{Date}", false, true));
    assertThat(all.scheduleRole()).isTrue();
  }
}
