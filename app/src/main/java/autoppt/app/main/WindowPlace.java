package autoppt.app.main;

import autoppt.core.settings.UserSettings.WindowBounds;
import java.awt.Rectangle;
import java.util.List;
import java.util.Optional;

/**
 * Where the main window opens (W1 step 4, interaction-spec Window size): at its saved size and
 * position, or 1100 by 700 centred on the main screen the first time; never smaller than 900 by
 * 600; and a saved position that is off every screen is moved onto the main screen, keeping its
 * size where it fits. Pure, so it is tested without a screen. Added 2026-12-25, u4-service-builder
 * code-generation, Step 18.
 */
public final class WindowPlace {

  public static final int WIDTH = 1100;
  public static final int HEIGHT = 700;
  public static final int MIN_WIDTH = 900;
  public static final int MIN_HEIGHT = 600;

  private WindowPlace() {}

  /**
   * @param screens the usable area of every screen
   * @param main the usable area of the main screen
   */
  public static Rectangle of(
      Optional<WindowBounds> saved, List<Rectangle> screens, Rectangle main) {
    if (saved.isEmpty()) {
      return centred(WIDTH, HEIGHT, main);
    }
    WindowBounds bounds = saved.get();
    int width = Math.max(MIN_WIDTH, bounds.width());
    int height = Math.max(MIN_HEIGHT, bounds.height());
    Rectangle wanted = new Rectangle(bounds.x(), bounds.y(), width, height);
    for (Rectangle screen : screens) {
      if (screen.intersects(wanted)) {
        return wanted;
      }
    }
    // Off every screen: onto the main screen, as large as saved where that fits.
    return centred(
        Math.min(width, Math.max(MIN_WIDTH, main.width)),
        Math.min(height, Math.max(MIN_HEIGHT, main.height)),
        main);
  }

  private static Rectangle centred(int width, int height, Rectangle main) {
    int x = main.x + Math.max(0, (main.width - width) / 2);
    int y = main.y + Math.max(0, (main.height - height) / 2);
    return new Rectangle(x, y, width, height);
  }

  /** The window's bounds as they are saved. */
  public static WindowBounds saved(Rectangle bounds) {
    return new WindowBounds(bounds.x, bounds.y, bounds.width, bounds.height);
  }
}
