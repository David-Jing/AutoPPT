package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.Icon;
import org.junit.jupiter.api.Test;

/**
 * The colour status icons, painted into images so they run headless. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 2.
 */
class StatusIconTest {

  private static final int AMBER = 0xF5A623;
  private static final int DARK = 0x1F1F1F;
  private static final int GREEN = 0x2E9E44;
  private static final int RED = 0xD93025;
  private static final int WHITE = 0xFFFFFF;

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

  /** The pixel holding this point of the icon's 16 by 16 drawing. */
  private static Color at(BufferedImage image, double x, double y) {
    double scale = image.getWidth() / 16.0;
    return new Color(image.getRGB((int) (x * scale), (int) (y * scale)), true);
  }

  private static void assertColour(Color actual, int rgb) {
    Color expected = new Color(rgb);
    assertThat(actual.getAlpha()).isEqualTo(255);
    assertThat(actual.getRed()).isCloseTo(expected.getRed(), within(10));
    assertThat(actual.getGreen()).isCloseTo(expected.getGreen(), within(10));
    assertThat(actual.getBlue()).isCloseTo(expected.getBlue(), within(10));
  }

  private static void assertClearCorners(BufferedImage image) {
    int last = image.getWidth() - 1;
    for (int x : new int[] {0, last}) {
      for (int y : new int[] {0, last}) {
        assertThat(new Color(image.getRGB(x, y), true).getAlpha()).isZero();
      }
    }
  }

  @Test
  void theWarningIsAnAmberTriangleWithADarkExclamationMark() {
    for (int size : new int[] {14, 28}) {
      BufferedImage image = painted(StatusIcon.WARNING.sized(size));
      assertColour(at(image, 5, 12), AMBER);
      assertClearCorners(image);
    }
    assertColour(at(painted(StatusIcon.WARNING.sized(28)), 8, 8), DARK);
  }

  @Test
  void doneIsAGreenCircleWithAWhiteTick() {
    for (int size : new int[] {14, 28}) {
      BufferedImage image = painted(StatusIcon.DONE.sized(size));
      assertColour(at(image, 8, 3), GREEN);
      assertClearCorners(image);
    }
    assertColour(at(painted(StatusIcon.DONE.sized(28)), 6.9, 11), WHITE);
  }

  @Test
  void aProblemIsARedCircleWithAWhiteCross() {
    for (int size : new int[] {14, 28}) {
      BufferedImage image = painted(StatusIcon.PROBLEM.sized(size));
      assertColour(at(image, 8, 3), RED);
      assertClearCorners(image);
    }
    assertColour(at(painted(StatusIcon.PROBLEM.sized(28)), 8, 8), WHITE);
  }

  @Test
  void anIconIsTheSizeAskedForWhichIsTheFontsSizeInPoints() {
    for (StatusIcon icon : StatusIcon.values()) {
      assertThat(icon.getIconWidth()).isEqualTo(14);
      assertThat(icon.getIconHeight()).isEqualTo(14);
      assertThat(icon.sized(20).getIconWidth()).isEqualTo(20);
      assertThat(icon.sized(20).getIconHeight()).isEqualTo(20);
      Icon large = icon.sized(new Font(Font.SANS_SERIF, Font.PLAIN, 28));
      assertThat(large.getIconWidth()).isEqualTo(28);
      assertThat(large.getIconHeight()).isEqualTo(28);
    }
  }

  @Test
  void eachIconSaysWhatItMeansByItsMessageKey() {
    // Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3.
    UiText text = new UiText();

    assertThat(StatusIcon.WARNING.key()).isEqualTo("status.warning");
    assertThat(StatusIcon.DONE.key()).isEqualTo("status.done");
    assertThat(StatusIcon.PROBLEM.key()).isEqualTo("status.problem");
    assertThat(text.get(StatusIcon.WARNING.key())).isEqualTo("Warning");
    assertThat(text.get(StatusIcon.DONE.key())).isEqualTo("Done");
    assertThat(text.get(StatusIcon.PROBLEM.key())).isEqualTo("Problem");
  }
}
