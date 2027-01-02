package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.function.ToIntFunction;
import org.junit.jupiter.api.Test;

/** The widths of the date picker and the slide list, with a made-up measure in place of a font. */
class WidthsTest {

  private static final ToIntFunction<String> SEVEN_A_LETTER = text -> text.length() * 7;

  @Test
  void theWidestTextByTheMeasureGivesTheWidth() {
    assertThat(Widths.widest(List.of("a", "abc", "ab"), SEVEN_A_LETTER)).isEqualTo(21);
    assertThat(Widths.widest(List.of(), SEVEN_A_LETTER)).isZero();
  }

  @Test
  void aTextTooWideIsCutWithAnEllipsisThatStillFits() {
    assertThat(Widths.cut("abcdef", 42, SEVEN_A_LETTER)).isEqualTo("abcdef");
    assertThat(Widths.cut("abcdef", 35, SEVEN_A_LETTER)).isEqualTo("abcd\u2026");
    // No space is left before the mark.
    assertThat(Widths.cut("abc def", 35, SEVEN_A_LETTER)).isEqualTo("abc\u2026");
    assertThat(Widths.cut("abcdef", 3, SEVEN_A_LETTER)).isEqualTo("\u2026");
  }

  @Test
  void theWidthNeededIsKeptBetweenTheLeastAndTheMost() {
    assertThat(Widths.clamp(100, 320, 450)).isEqualTo(320);
    assertThat(Widths.clamp(400, 320, 450)).isEqualTo(400);
    assertThat(Widths.clamp(900, 320, 450)).isEqualTo(450);
  }
}
