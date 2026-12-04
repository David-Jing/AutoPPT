package autoppt.core.layout;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.util.List;
import org.junit.jupiter.api.Test;

@U2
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
  void lineHeightGrowsWithTheFontSize() {
    double small = measurer.lineHeight(TextMeasurer.BUNDLED_FAMILY, 14);
    double large = measurer.lineHeight(TextMeasurer.BUNDLED_FAMILY, 28);

    assertThat(small).isPositive();
    assertThat(large).isCloseTo(small * 2, org.assertj.core.data.Offset.offset(0.01));
  }
}
