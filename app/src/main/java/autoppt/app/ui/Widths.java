package autoppt.app.ui;

import java.util.Collection;
import java.util.function.ToIntFunction;

/**
 * How wide a control must be to show its text whole, with no Swing in it. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback.
 */
public final class Widths {

  private Widths() {}

  /** The width of the widest of these texts by this measure; 0 when there are none. */
  public static int widest(Collection<String> texts, ToIntFunction<String> measure) {
    return texts.stream().mapToInt(measure).max().orElse(0);
  }

  /** The needed width, but never less than {@code least} and never more than {@code most}. */
  public static int clamp(int needed, int least, int most) {
    return Math.clamp(needed, least, most);
  }

  /**
   * The text as it fits this width by this measure: whole when it fits, else the most of its first
   * code points that fit with "…" after them, with no space before the mark. Only "…" when nothing
   * else fits. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  public static String cut(String text, int width, ToIntFunction<String> measure) {
    if (measure.applyAsInt(text) <= width) {
      return text;
    }
    for (int end = text.length(); end > 0; end = text.offsetByCodePoints(end, -1)) {
      String shorter = text.substring(0, end).stripTrailing() + "\u2026";
      if (measure.applyAsInt(shorter) <= width) {
        return shorter;
      }
    }
    return "\u2026";
  }
}
