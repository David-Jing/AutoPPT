package autoppt.app.ui;

import java.awt.Color;
import javax.swing.UIManager;

/**
 * A row's main setting as the slide list and the progress dialog draw it: cut at 20 characters, in
 * a muted grey, so the two never drift. Added 2026-12-26, u4-service-builder code-generation, Step
 * 20 feedback 25.
 */
public final class SettingText {

  /**
   * The most characters of a setting that show, in code points; a longer one is cut there with "…".
   * The accessible names and the support text keep it whole.
   */
  private static final int MOST = 20;

  /** The least contrast of the setting on its background (WCAG 1.4.3). */
  private static final double LEAST_CONTRAST = 4.5;

  private SettingText() {}

  /** The setting whole up to 20 code points, else those and "…". */
  public static String shortened(String setting) {
    if (setting.codePointCount(0, setting.length()) <= MOST) {
      return setting;
    }
    return setting.substring(0, setting.offsetByCodePoints(0, MOST)) + "\u2026";
  }

  /**
   * The theme's disabled-text grey, darkened or lightened toward the text's colour until it reads
   * on the background. Read each time, so it follows a change of theme.
   */
  public static Color muted(Color text, Color background) {
    return Contrast.muted(
        UIManager.getColor("Label.disabledForeground"), text, background, LEAST_CONTRAST);
  }
}
