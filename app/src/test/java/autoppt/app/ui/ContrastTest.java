package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Color;
import org.junit.jupiter.api.Test;

/**
 * The WCAG contrast maths behind the slide list's muted setting. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 6-8.
 */
class ContrastTest {

  private static final Color MID_GREY = new Color(0x80, 0x80, 0x80);

  @Test
  void theRatioIsWcagsFrom1To21InEitherOrder() {
    assertThat(Contrast.luminance(Color.BLACK)).isZero();
    assertThat(Contrast.luminance(Color.WHITE)).isCloseTo(1.0, within(1e-9));
    assertThat(Contrast.ratio(Color.BLACK, Color.WHITE)).isCloseTo(21.0, within(1e-9));
    assertThat(Contrast.ratio(Color.WHITE, Color.BLACK)).isCloseTo(21.0, within(1e-9));
    assertThat(Contrast.ratio(MID_GREY, MID_GREY)).isCloseTo(1.0, within(1e-9));
    assertThat(Contrast.ratio(new Color(0x76, 0x76, 0x76), Color.WHITE))
        .isCloseTo(4.54, within(0.01));
  }

  @Test
  void aPreferredColourThatReadsAlreadyIsKept() {
    Color preferred = new Color(0x55, 0x55, 0x55);

    assertThat(Contrast.muted(preferred, Color.BLACK, Color.WHITE, 4.5)).isEqualTo(preferred);
  }

  @Test
  void aPreferredColourThatIsTooFaintMovesTowardTheTextColourOnlyAsFarAsNeeded() {
    Color onWhite = Contrast.muted(MID_GREY, Color.BLACK, Color.WHITE, 4.5);
    Color onDark = Contrast.muted(MID_GREY, Color.WHITE, new Color(0x46, 0x49, 0x4b), 4.5);

    assertThat(Contrast.ratio(onWhite, Color.WHITE)).isBetween(4.5, 4.7);
    assertThat(Contrast.ratio(onDark, new Color(0x46, 0x49, 0x4b))).isBetween(4.5, 4.7);
  }

  @Test
  void withNoPreferredColourOneBetweenTheTextAndTheBackgroundIsUsed() {
    Color muted = Contrast.muted(null, Color.BLACK, Color.WHITE, 4.5);

    assertThat(muted).isNotEqualTo(Color.BLACK);
    assertThat(Contrast.ratio(muted, Color.WHITE)).isGreaterThanOrEqualTo(4.5);
  }

  @Test
  void theTextColourItselfIsUsedWhenNothingQuieterReads() {
    Color faintText = new Color(0x88, 0x88, 0x88);

    assertThat(Contrast.muted(Color.LIGHT_GRAY, faintText, Color.WHITE, 4.5)).isEqualTo(faintText);
  }
}
