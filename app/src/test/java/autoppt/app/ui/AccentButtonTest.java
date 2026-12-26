package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.settings.UserSettings.Theme;
import com.formdev.flatlaf.FlatClientProperties;
import com.formdev.flatlaf.ui.FlatStylingSupport;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import javax.swing.JButton;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The accent-coloured button under either theme, built without a frame so it runs headless. Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 9. Written before the code.
 */
class AccentButtonTest {

  private final LookAndFeel before = UIManager.getLookAndFeel();

  @AfterEach
  void restore() throws Exception {
    UIManager.put("Spinner.editorAlignment", null);
    UIManager.setLookAndFeel(before);
  }

  private static JButton accented() {
    JButton button = new JButton("Make slides");
    AccentButton.style(button);
    return button;
  }

  private static Color accent() {
    return UIManager.getColor("Component.accentColor");
  }

  /** The colour painted inside the button's left margin, clear of its text and border. */
  private static Color painted(JButton button) {
    button.setSize(button.getPreferredSize());
    BufferedImage image =
        new BufferedImage(button.getWidth(), button.getHeight(), BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    button.paint(graphics);
    graphics.dispose();
    return new Color(image.getRGB(7, button.getHeight() / 2));
  }

  @Test
  void itsBackgroundIsTheAccentAndItsTextReadsOnItInBothThemes() {
    for (Theme theme : Theme.values()) {
      Themes.apply(theme);

      JButton button = accented();

      assertThat(button.getBackground().getRGB()).as("%s", theme).isEqualTo(accent().getRGB());
      assertThat(button.getBackground().getRGB())
          .as("%s differs from a normal button", theme)
          .isNotEqualTo(new JButton().getBackground().getRGB());
      assertThat(Contrast.ratio(button.getForeground(), button.getBackground()))
          .as("%s contrast", theme)
          .isGreaterThanOrEqualTo(4.5);
    }
  }

  @Test
  void itIsPaintedInTheAccentAndLooksDisabledAsAnyButtonDoes() {
    for (Theme theme : Theme.values()) {
      Themes.apply(theme);
      JButton button = accented();

      assertThat(painted(button).getRGB()).as("%s", theme).isEqualTo(accent().getRGB());

      button.setEnabled(false);
      JButton plain = new JButton("Make slides");
      plain.setEnabled(false);
      assertThat(painted(button)).as("%s disabled", theme).isEqualTo(painted(plain));
    }
  }

  @Test
  void itFollowsAChangeOfTheme() {
    Themes.apply(Theme.LIGHT);
    JButton button = accented();
    Color light = accent();

    for (Theme theme : new Theme[] {Theme.DARK, Theme.LIGHT, Theme.DARK}) {
      Themes.apply(theme);
      SwingUtilities.updateComponentTreeUI(button);

      assertThat(button.getBackground().getRGB()).as("%s", theme).isEqualTo(accent().getRGB());
      assertThat(painted(button).getRGB()).as("%s painted", theme).isEqualTo(accent().getRGB());
      assertThat(Contrast.ratio(button.getForeground(), button.getBackground()))
          .as("%s contrast", theme)
          .isGreaterThanOrEqualTo(4.5);
    }
    assertThat(accent()).isNotEqualTo(light);
  }

  @Test
  void theTextAlsoReadsWhileThePointerIsOverItOrPressesIt() {
    for (Theme theme : Theme.values()) {
      Themes.apply(theme);
      JButton button = accented();

      button.getModel().setRollover(true);
      Color hover = painted(button);
      button.getModel().setArmed(true);
      button.getModel().setPressed(true);
      Color pressed = painted(button);

      assertThat(hover).as("%s hover", theme).isNotEqualTo(accent());
      assertThat(pressed).as("%s pressed", theme).isNotEqualTo(accent()).isNotEqualTo(hover);
      for (Color state : new Color[] {hover, pressed}) {
        assertThat(Contrast.ratio(button.getForeground(), state))
            .as("%s contrast", theme)
            .isGreaterThanOrEqualTo(4.5);
      }
    }
  }

  /**
   * A ring in a colour that stands out from the window shows where the focus is. Added 2026-12-25,
   * u4-service-builder code-generation, Step 20 review fixes; written before the code.
   */
  @Test
  void itsFocusRingStandsOutFromTheWindowInBothThemes() {
    for (Theme theme : Theme.values()) {
      Themes.apply(theme);
      JButton button = accented();

      String style = (String) button.getClientProperty(FlatClientProperties.STYLE);
      assertThat(style)
          .as("%s", theme)
          .contains("focusWidth: 2", "focusColor: #", "focusedBorderColor: #");
      FlatStylingSupport.StyleableUI ui = (FlatStylingSupport.StyleableUI) button.getUI();
      assertThat(ui.getStyleableValue(button, "focusWidth")).isEqualTo(2);
      for (String key : new String[] {"focusColor", "focusedBorderColor"}) {
        Color ring = (Color) ui.getStyleableValue(button, key);
        assertThat(Contrast.ratio(ring, UIManager.getColor("Panel.background")))
            .as("%s %s", theme, key)
            .isGreaterThanOrEqualTo(3);
      }
    }
  }

  @Test
  void theTextIsWhiteWhereItReadsAndBlackWhereItDoesNot() {
    assertThat(AccentButton.colours(new Color(0x2675BF)).text()).isEqualTo(Color.WHITE);
    assertThat(AccentButton.colours(new Color(0x4B6EAF)).text()).isEqualTo(Color.WHITE);
    assertThat(AccentButton.colours(new Color(0xFFCC00)).text()).isEqualTo(Color.BLACK);
    for (int rgb : new int[] {0x2675BF, 0x4B6EAF, 0xFFCC00, 0x777777, 0x000000, 0xFFFFFF}) {
      AccentButton.Colours colours = AccentButton.colours(new Color(rgb));
      for (Color state : new Color[] {colours.background(), colours.hover(), colours.pressed()}) {
        assertThat(Contrast.ratio(colours.text(), state))
            .as("%06x", rgb)
            .isGreaterThanOrEqualTo(4.5);
      }
    }
  }
}
