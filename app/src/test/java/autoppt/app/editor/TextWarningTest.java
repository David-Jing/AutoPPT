package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The warning under a text box (FR9.2, AC9.1.2). Added 2026-12-25, u4-service-builder
 * code-generation, Step 15. Written after the code.
 */
class TextWarningTest {

  private static final String WARNING =
      "\u26a0 Some of this can't be shown on the slides and will appear as plain text.";

  private final TextWarning warning = new TextWarning(new UiText());

  @Test
  void whatTheSlidesShowGivesNoWarning() {
    assertThat(
            List.of(
                "",
                "Tea after the service",
                "**Bold** and *italic* with a [link](https://example.org)",
                "- one\n- two",
                "1. first\n2. second",
                "Line one\nLine two\n\nA new paragraph",
                "5 > 3 and 2 < 4"))
        .allSatisfy(text -> assertThat(warning.warning(text)).as(text).isEmpty());
  }

  @Test
  void eachKindTheLayoutWritesAsPlainTextShowsTheWarning() {
    assertThat(
            List.of(
                "# Notice",
                "> a quote",
                "```\ncode\n```",
                "use `this`",
                "    indented code",
                "<b>bold</b>",
                "before\n\n---\n\nafter",
                "![picture](https://example.org/a.png)"))
        .allSatisfy(text -> assertThat(warning.warning(text)).as(text).isEqualTo(WARNING));
  }

  @Test
  void aLineThatStartsAndEndsWithABarIsAPastedTable() {
    assertThat(warning.warning("| Name | Role |\n| Peter | Usher |")).isEqualTo(WARNING);
    assertThat(warning.warning("Peter | Usher")).isEmpty();
  }

  @Test
  void theWarningGoesAwayAsSoonAsTheTextNoLongerHasOne() {
    assertThat(warning.warning("# Notice")).isEqualTo(WARNING);
    assertThat(warning.warning("Notice")).isEmpty();
  }

  @Test
  void windowsLineBreaksAreReadLikeAnyOther() {
    assertThat(warning.warning("Tea\r\n> quote")).isEqualTo(WARNING);
    assertThat(warning.warning("Tea\r\nChoir")).isEmpty();
  }
}
