package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.settings.UserSettings.Theme;
import javax.swing.JSpinner;
import javax.swing.LookAndFeel;
import javax.swing.SpinnerDateModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The date text stays left aligned under either theme, built without a frame so it runs headless.
 * Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3. Written after the code.
 */
class ThemesTest {

  private final LookAndFeel before = UIManager.getLookAndFeel();

  @AfterEach
  void restore() throws Exception {
    UIManager.put("Spinner.editorAlignment", null);
    UIManager.setLookAndFeel(before);
  }

  private static JSpinner dateSpinner() {
    JSpinner spinner = new JSpinner(new SpinnerDateModel());
    spinner.setEditor(new JSpinner.DateEditor(spinner, "d MMM yyyy"));
    return spinner;
  }

  private static int alignment(JSpinner spinner) {
    return ((JSpinner.DefaultEditor) spinner.getEditor()).getTextField().getHorizontalAlignment();
  }

  @Test
  void aDateSpinnerIsLeftAlignedUnderEitherThemeAlsoAfterItsTreeIsUpdated() {
    for (Theme theme : Theme.values()) {
      Themes.apply(theme);
      JSpinner spinner = dateSpinner();

      assertThat(alignment(spinner))
          .as("%s", theme)
          .isIn(SwingConstants.LEADING, SwingConstants.LEFT);
      SwingUtilities.updateComponentTreeUI(spinner);
      assertThat(alignment(spinner))
          .as("%s after the tree is updated", theme)
          .isIn(SwingConstants.LEADING, SwingConstants.LEFT);
    }
  }

  @Test
  void aSpinnerMadeBeforeTheThemeChangesStaysLeftAligned() {
    Themes.apply(Theme.LIGHT);
    JSpinner spinner = dateSpinner();

    Themes.apply(Theme.DARK);
    SwingUtilities.updateComponentTreeUI(spinner);

    assertThat(alignment(spinner)).isIn(SwingConstants.LEADING, SwingConstants.LEFT);
  }
}
