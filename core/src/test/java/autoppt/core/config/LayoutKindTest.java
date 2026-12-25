package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The layout kinds of slide-types.yaml (contract C7, plan Step 3). */
class LayoutKindTest {

  @ParameterizedTest
  @CsvSource({
    "passage, PASSAGE",
    "reference-passage, REFERENCE_PASSAGE",
    "hymn, HYMN",
    "text-blocks, TEXT_BLOCKS",
    "quote, QUOTE",
    "header, HEADER",
    "static, STATIC",
    "schedule, SCHEDULE",
    "title-only, TITLE_ONLY",
    // Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
    "sermon, SERMON"
  })
  void eachKindIsReadFromItsSlideTypesString(String written, LayoutKind kind) {
    assertThat(LayoutKind.of(written)).contains(kind);
  }

  @ParameterizedTest
  @ValueSource(strings = {"Passage", "reference_passage", "PASSAGE", " hymn", "credits", ""})
  void aStringThatIsNotOneOfTheKindsAsWrittenGivesNoKind(String written) {
    assertThat(LayoutKind.of(written)).isEmpty();
  }
}
