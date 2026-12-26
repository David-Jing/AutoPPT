package autoppt.app.ui;

import java.awt.Color;

/**
 * WCAG 2 contrast between two colours, and a quieter text colour that still reads, with no Swing in
 * it. Alpha is not counted. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback
 * 6-8.
 */
public final class Contrast {

  private Contrast() {}

  /** WCAG's relative luminance: 0 for black, 1 for white. */
  public static double luminance(Color colour) {
    return 0.2126 * linear(colour.getRed())
        + 0.7152 * linear(colour.getGreen())
        + 0.0722 * linear(colour.getBlue());
  }

  /** WCAG's contrast ratio of the two colours, from 1 to 21, given in either order. */
  public static double ratio(Color one, Color other) {
    double first = luminance(one);
    double second = luminance(other);
    return (Math.max(first, second) + 0.05) / (Math.min(first, second) + 0.05);
  }

  /**
   * A text colour quieter than {@code text} with at least {@code least} contrast on {@code
   * background}: {@code preferred}, moved toward {@code text} in steps of one hundredth only as far
   * as it needs to reach that contrast.
   *
   * @param preferred the wished-for colour; {@code null} for halfway between text and background
   * @return {@code text} itself when nothing quieter reaches the contrast
   */
  public static Color muted(Color preferred, Color text, Color background, double least) {
    Color start = preferred != null ? preferred : blend(background, text, 0.5);
    for (int step = 0; step < 100; step++) {
      Color colour = blend(start, text, step / 100.0);
      if (ratio(colour, background) >= least) {
        return colour;
      }
    }
    return text;
  }

  /**
   * The colour that share of the way from one to the other. Changed 2026-12-25, u4-service-builder
   * code-generation, Step 20 feedback 9: used by {@link AccentButton} too.
   */
  static Color blend(Color from, Color to, double share) {
    return new Color(
        mix(from.getRed(), to.getRed(), share),
        mix(from.getGreen(), to.getGreen(), share),
        mix(from.getBlue(), to.getBlue(), share));
  }

  private static int mix(int from, int to, double share) {
    return (int) Math.round(from + (to - from) * share);
  }

  /** An sRGB channel, 0 to 255, as linear light. */
  private static double linear(int channel) {
    double value = channel / 255.0;
    return value <= 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
  }
}
