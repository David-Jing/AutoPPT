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

  // Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 30.
  private static final String HIDDEN_WARNING = "\u26a0 Some of this won't show on the slides.";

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
                "![picture](https://example.org/a.png)"))
        .allSatisfy(text -> assertThat(warning.warning(text)).as(text).isEqualTo(WARNING));
  }

  // Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 31: the slides show
  // nothing for a horizontal line.
  @Test
  void aHorizontalLineShowsTheWontShowWarning() {
    assertThat(List.of("before\n\n---\n\nafter", "***", "* * *"))
        .allSatisfy(text -> assertThat(warning.warning(text)).as(text).isEqualTo(HIDDEN_WARNING));
  }

  // The tests for emphasis marks left as text and for parts that show nothing were added
  // 2026-12-26, u4-service-builder code-generation, Step 20 feedback 30, before the code.

  @Test
  void twoOrMoreEmphasisMarksLeftAsTextShowThePlainTextWarning() {
    assertThat(List.of("**", "__", "a ** b", "a *** b", "Tea ** ** today"))
        .allSatisfy(text -> assertThat(warning.warning(text)).as(text).isEqualTo(WARNING));
  }

  @Test
  void aLinkBoldOrItalicPartWithNothingToSeeShowsTheWontShowWarning() {
    assertThat(
            List.of(
                "[](example)",
                "[ ](x)",
                "** **",
                "__ __",
                "**\u200b**",
                "**[](x)**",
                "Tea [](x) today",
                "- [](x)"))
        .allSatisfy(text -> assertThat(warning.warning(text)).as(text).isEqualTo(HIDDEN_WARNING));
  }

  @Test
  void partsThatShowAndSingleMarksGiveNoWarning() {
    assertThat(
            List.of(
                "**bold**", "*it*", "[word](x)", "5 * 3", "snake_case", "Tea after the service"))
        .allSatisfy(text -> assertThat(warning.warning(text)).as(text).isEmpty());
  }

  @Test
  void aBoxWithBothKindsShowsOnlyThePlainTextWarning() {
    // The last one, a horizontal line, was added 2026-12-26, u4-service-builder code-generation,
    // Step 20 feedback 31.
    assertThat(
            List.of(
                "** [](x)",
                "[](x)\n\n**",
                "# Notice\n\n[](x)",
                "** **\n\n> a quote",
                "# Notice\n\n---"))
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
