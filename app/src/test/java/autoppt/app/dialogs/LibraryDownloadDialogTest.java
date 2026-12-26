package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.core.settings.UserSettings.Theme;
import java.awt.Component;
import java.util.Arrays;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.LookAndFeel;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The full download's content, built with no window. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 review fixes; written before the code.
 */
class LibraryDownloadDialogTest {

  private final LookAndFeel before = UIManager.getLookAndFeel();

  @AfterEach
  void restore() throws Exception {
    UIManager.put("Spinner.editorAlignment", null);
    UIManager.setLookAndFeel(before);
  }

  @Test
  void theBarKeptFromAnEarlierDownloadTakesTheThemeInUseWhenItShows() {
    Themes.apply(Theme.LIGHT);
    LibraryDownloadDialog dialog = new LibraryDownloadDialog(() -> null, new UiText());

    Themes.apply(Theme.DARK);
    JPanel content = dialog.content();

    Component bar =
        Arrays.stream(content.getComponents())
            .filter(c -> c instanceof JProgressBar)
            .findFirst()
            .orElseThrow();
    assertThat(bar.getBackground().getRGB())
        .isEqualTo(UIManager.getColor("ProgressBar.background").getRGB());
  }
}
