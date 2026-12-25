package autoppt.app.ui;

import autoppt.core.settings.UserSettings.Theme;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLaf;
import com.formdev.flatlaf.FlatLightLaf;

/**
 * FlatLaf Light or FlatLaf Dark (functional-spec R25, security-design S7). Every screen uses
 * FlatLaf's own colours from the look and feel, never colours of its own, so both themes keep the
 * contrast FlatLaf was made with. Added 2026-12-25, u4-service-builder code-generation, Step 16.
 */
public final class Themes {

  private Themes() {}

  /** Sets the theme and updates every open window at once. Swing thread only. */
  public static void apply(Theme theme) {
    if (theme == Theme.DARK) {
      FlatDarkLaf.setup();
    } else {
      FlatLightLaf.setup();
    }
    FlatLaf.updateUI();
  }
}
