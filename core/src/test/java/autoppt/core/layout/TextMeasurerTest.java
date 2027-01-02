package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextMeasurerTest {

  private final TextMeasurer measurer = TextMeasurer.bundled();

  @Test
  void bundledFontIsTexGyreAdventor() {
    assertThat(measurer.supports(TextMeasurer.BUNDLED_FAMILY)).isTrue();
    assertThat(measurer.supports("Century Gothic")).isFalse();
  }

  @Test
  void shortTextStaysOnOneLine() {
    assertThat(measurer.wrap(TextMeasurer.BUNDLED_FAMILY, "In the beginning", 28, 600))
        .containsExactly("In the beginning");
  }

  @Test
  void longTextWrapsAtWordsWithinTheWidth() {
    String text = "In the beginning God created the heavens and the earth.";

    List<String> lines = measurer.wrap(TextMeasurer.BUNDLED_FAMILY, text, 28, 300);

    assertThat(lines).hasSizeGreaterThan(1);
    assertThat(String.join(" ", lines)).isEqualTo(text);
    for (String line : lines) {
      assertThat(measurer.width(TextMeasurer.BUNDLED_FAMILY, line, 28)).isLessThanOrEqualTo(300);
    }
  }

  @Test
  void wordWiderThanTheBoxIsBrokenInside() {
    List<String> lines = measurer.wrap(TextMeasurer.BUNDLED_FAMILY, "Mahershalalhashbaz", 28, 80);

    assertThat(lines).hasSizeGreaterThan(1);
    assertThat(String.join("", lines)).isEqualTo("Mahershalalhashbaz");
  }

  @Test
  void midWordBreaksAreMarkedSoTheLinesJoinBackToTheText() {
    String text = "In Mahershalalhashbaz end";

    List<TextMeasurer.Line> lines = measurer.wrapLines(TextMeasurer.BUNDLED_FAMILY, text, 28, 80);

    assertThat(lines).anyMatch(TextMeasurer.Line::endsMidWord);
    assertThat(lines.getLast().endsMidWord()).isFalse();
    assertThat(TextMeasurer.join(lines)).isEqualTo(text);
  }

  @Test
  void aWordIsNeverBrokenInsideASurrogatePair() {
    String word = "\uD83D\uDE00".repeat(12);

    List<TextMeasurer.Line> lines = measurer.wrapLines(TextMeasurer.BUNDLED_FAMILY, word, 28, 40);

    assertThat(lines).hasSizeGreaterThan(1);
    for (TextMeasurer.Line line : lines) {
      assertThat(Character.isLowSurrogate(line.text().charAt(0))).isFalse();
      assertThat(Character.isHighSurrogate(line.text().charAt(line.text().length() - 1))).isFalse();
    }
    assertThat(TextMeasurer.join(lines)).isEqualTo(word);
  }

  @Test
  void aWordIsNeverBrokenInsideALetterMadeOfSeveralCodePoints() {
    // "e" with a combining acute accent, and a family emoji joined with zero-width joiners.
    String accented = "e\u0301".repeat(12);
    String family = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67".repeat(6);

    for (String word : List.of(accented, family)) {
      List<TextMeasurer.Line> lines = measurer.wrapLines(TextMeasurer.BUNDLED_FAMILY, word, 28, 40);

      assertThat(lines).hasSizeGreaterThan(1);
      for (TextMeasurer.Line line : lines) {
        assertThat(line.text()).doesNotStartWith("\u0301").doesNotStartWith("\u200D");
        assertThat(line.text()).doesNotEndWith("\u200D");
      }
      assertThat(TextMeasurer.join(lines)).isEqualTo(word);
    }
  }

  @Test
  void emptyTextGivesNoLines() {
    assertThat(measurer.wrap(TextMeasurer.BUNDLED_FAMILY, "   ", 28, 300)).isEmpty();
  }

  @Test
  void lineHeightGrowsWithTheFontSize() {
    double small = measurer.lineHeight(TextMeasurer.BUNDLED_FAMILY, 14);
    double large = measurer.lineHeight(TextMeasurer.BUNDLED_FAMILY, 28);

    assertThat(small).isPositive();
    assertThat(large).isCloseTo(small * 2, org.assertj.core.data.Offset.offset(0.01));
  }
}
