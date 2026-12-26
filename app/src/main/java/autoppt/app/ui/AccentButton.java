package autoppt.app.ui;

import com.formdev.flatlaf.FlatClientProperties;
import java.awt.Color;
import javax.swing.JButton;
import javax.swing.UIManager;

/**
 * A button filled with FlatLaf's accent colour, for the one action that should stand out. Its text
 * is white where that reads on the accent, else black. It follows a change of theme, is no default
 * button, and looks as any button does while disabled. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 9. While it has the focus, a ring in the theme's text colour
 * surrounds it, since the accent ring FlatLaf would draw barely shows (Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 review fixes).
 */
public final class AccentButton {

  /** The least contrast of the text on the button (WCAG 1.4.3). */
  private static final double LEAST_CONTRAST = 4.5;

  /**
   * The width of the focus ring, in points. Added 2026-12-25, u4-service-builder code-generation,
   * Step 20 review fixes.
   */
  private static final int RING = 2;

  /** How far the accent moves away from the text under the pointer, and when pressed. */
  private static final double HOVER = 0.08;

  private static final double PRESSED = 0.16;

  /** The button's enabled colours. */
  record Colours(Color background, Color hover, Color pressed, Color text) {}

  private AccentButton() {}

  /**
   * The colours for this accent. White or black always reaches the contrast, and the hover and
   * pressed colours move away from the text, so it reads in every state.
   */
  static Colours colours(Color accent) {
    boolean white = Contrast.ratio(Color.WHITE, accent) >= LEAST_CONTRAST;
    Color text = white ? Color.WHITE : Color.BLACK;
    Color away = white ? Color.BLACK : Color.WHITE;
    return new Colours(
        accent, Contrast.blend(accent, away, HOVER), Contrast.blend(accent, away, PRESSED), text);
  }

  /** Colours the button from the theme now, and again after each change of theme. */
  public static void style(JButton button) {
    apply(button);
    button.addPropertyChangeListener("UI", event -> apply(button));
  }

  private static void apply(JButton button) {
    Color accent = UIManager.getColor("Component.accentColor");
    Color ring = UIManager.getColor("Label.foreground");
    if (accent == null || ring == null) {
      return; // Not a FlatLaf look and feel.
    }
    Colours colours = colours(accent);
    // The focused colour is given too: FlatLaf's own would replace the accent under the text.
    button.putClientProperty(
        FlatClientProperties.STYLE,
        "background: "
            + hex(colours.background())
            + "; focusedBackground: "
            + hex(colours.background())
            + "; hoverBackground: "
            + hex(colours.hover())
            + "; pressedBackground: "
            + hex(colours.pressed())
            + "; foreground: "
            + hex(colours.text())
            // The focus ring outside the fill, in a colour that stands out from the window
            // (Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
            + "; focusWidth: "
            + RING
            + "; focusColor: "
            + hex(ring)
            + "; focusedBorderColor: "
            + hex(ring));
  }

  private static String hex(Color colour) {
    return String.format("#%06x", colour.getRGB() & 0xFFFFFF);
  }
}
