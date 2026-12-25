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
}
