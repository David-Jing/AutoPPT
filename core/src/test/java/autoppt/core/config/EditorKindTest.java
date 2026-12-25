package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The editor kinds of slide-types.yaml (contract C7; Q12 A, Q13). Added 2026-12-25,
 * u4-service-builder code-generation, Step 2.
 */
class EditorKindTest {

  @ParameterizedTest
  @CsvSource({
    "passage, PASSAGE",
    "reference-passage, REFERENCE_PASSAGE",
    "hymn, HYMN",
    "text-blocks, TEXT_BLOCKS",
    "catechism, CATECHISM",
    "quote, QUOTE",
    "schedule, SCHEDULE",
    "header, HEADER",
    "sermon-header, SERMON_HEADER",
    "title-only, TITLE_ONLY",
    "static, STATIC"
  })
  void eachEditorIsReadFromItsSlideTypesString(String written, EditorKind kind) {
    assertThat(EditorKind.of(written)).contains(kind);
  }

  @ParameterizedTest
  @ValueSource(strings = {"Sermon-Header", "sermon_header", "SERMON_HEADER", " catechism", "", "x"})
  void aStringThatIsNotOneOfTheEditorsAsWrittenGivesNoEditor(String written) {
    assertThat(EditorKind.of(written)).isEmpty();
  }

  private static SlideType withEditor(Optional<String> editor) {
    return new SlideType(
        "t",
        Optional.of("T"),
        List.of("autoppt:title-text 1"),
        "header",
        editor,
        Optional.empty(),
        OptionalInt.empty(),
        OptionalDouble.empty(),
        Optional.empty());
  }

  @ParameterizedTest
  @CsvSource({"sermon-header, SERMON_HEADER", "text-blocks, TEXT_BLOCKS", "catechism, CATECHISM"})
  void aSlideTypeKnowsItsEditorKind(String written, EditorKind kind) {
    assertThat(withEditor(Optional.of(written)).editorKind()).contains(kind);
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "sermon header"})
  void aSlideTypeWithNoOrAnUnknownEditorHasNoEditorKind(String written) {
    Optional<String> editor = written.isEmpty() ? Optional.empty() : Optional.of(written);

    assertThat(withEditor(editor).editorKind()).isEmpty();
    assertThat(withEditor(editor).hasTextBlocksEditor()).isFalse();
  }
}
