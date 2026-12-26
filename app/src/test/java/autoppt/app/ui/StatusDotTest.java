package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Map;
import javax.swing.Icon;
import org.junit.jupiter.api.Test;

/**
 * The sign-in status dots, painted into images so they run headless. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 4.
 */
class StatusDotTest {

  private static final Map<StatusDot, Integer> COLOURS =
      Map.of(StatusDot.GREEN, 0x2E9E44, StatusDot.AMBER, 0xF5A623, StatusDot.RED, 0xD93025);

  private static BufferedImage painted(Icon icon) {
    BufferedImage image =
        new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
    Graphics2D graphics = image.createGraphics();
    try {
      icon.paintIcon(null, graphics, 0, 0);
    } finally {
      graphics.dispose();
    }
    return image;
  }

  private static int alpha(BufferedImage image, int x, int y) {
    return new Color(image.getRGB(x, y), true).getAlpha();
  }

  @Test
  void eachDotIsAFilledCircleOfItsColourSmallerThanTheIcon() {
    assertThat(COLOURS).containsOnlyKeys(StatusDot.values());
    for (StatusDot dot : StatusDot.values()) {
      for (int size : new int[] {14, 28}) {
        BufferedImage image = painted(dot.sized(size));
        Color centre = new Color(image.getRGB(size / 2, size / 2), true);
        Color expected = new Color(COLOURS.get(dot));
        assertThat(centre.getAlpha()).isEqualTo(255);
        assertThat(centre.getRed()).isCloseTo(expected.getRed(), within(10));
        assertThat(centre.getGreen()).isCloseTo(expected.getGreen(), within(10));
        assertThat(centre.getBlue()).isCloseTo(expected.getBlue(), within(10));
        int last = size - 1;
        for (int x : new int[] {0, last}) {
          for (int y : new int[] {0, last}) {
            assertThat(alpha(image, x, y)).isZero();
          }
        }
        // Smaller than the font: the middle of each edge is clear too.
        assertThat(alpha(image, size / 2, 1)).isZero();
        assertThat(alpha(image, 1, size / 2)).isZero();
      }
    }
  }

  @Test
  void aDotsIconIsAsTallAndWideAsTheFontsSizeInPoints() {
    for (StatusDot dot : StatusDot.values()) {
      assertThat(dot.getIconWidth()).isEqualTo(14);
      assertThat(dot.getIconHeight()).isEqualTo(14);
      Icon large = dot.sized(new Font(Font.SANS_SERIF, Font.PLAIN, 28));
      assertThat(large.getIconWidth()).isEqualTo(28);
      assertThat(large.getIconHeight()).isEqualTo(28);
    }
  }

  @Test
  void eachDotSaysWhatItMeansByItsMessageKey() {
    UiText text = new UiText();

    assertThat(StatusDot.GREEN.key()).isEqualTo("status.signedIn");
    assertThat(StatusDot.AMBER.key()).isEqualTo("status.offline");
    assertThat(StatusDot.RED.key()).isEqualTo("status.signInNeeded");
    assertThat(text.get(StatusDot.GREEN.key())).isEqualTo("Signed in");
    assertThat(text.get(StatusDot.AMBER.key())).isEqualTo("Offline");
    assertThat(text.get(StatusDot.RED.key())).isEqualTo("Sign in needed");
  }
}
