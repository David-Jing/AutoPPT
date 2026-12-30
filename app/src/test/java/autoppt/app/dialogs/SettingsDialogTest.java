package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.StatusLine;
import autoppt.app.ui.Themes;
import autoppt.app.ui.UiText;
import autoppt.core.settings.UserSettings.Theme;
import java.awt.Component;
import java.awt.Container;
import java.awt.Point;
import java.util.List;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Settings' hymn rows, laid out with no window: nothing moves as their lines change. Added
 * 2026-12-30, u5-hymns-and-sharing code-generation, Step 22 feedback 3; written after the code.
 */
class SettingsDialogTest {

  /** Settings is 480 wide, less the body's 16 each side and a Windows window's 8 each side. */
  private static final int WIDTH = 480 - 2 * 16 - 2 * 8;

  private final LookAndFeel before = UIManager.getLookAndFeel();
  private final UiText text = new UiText();

  private JPanel column;
  private JButton reset;
  private StatusLine checkLine;
  private StatusLine resetLine;

  @BeforeEach
  void layTheRowsOut() {
    // The app's own look and feel, so the texts wrap as they do on screen.
    Themes.apply(Theme.LIGHT);
    column = new JPanel();
    column.setLayout(new BoxLayout(column, BoxLayout.Y_AXIS));
    reset = new JButton(text.get("hymn.reloadAll"));
    checkLine = new StatusLine("settings.updateLine");
    resetLine = new StatusLine("settings.reloadResult");
    SettingsDialog.addHymnRows(
        column,
        new JButton(text.get("settings.checkForUpdates")),
        checkLine,
        reset,
        resetLine,
        text.get("settings.reloadHint"));
    column.setSize(WIDTH, 400);
    layOut();
  }

  @AfterEach
  void restore() throws Exception {
    UIManager.put("Spinner.editorAlignment", null);
    UIManager.setLookAndFeel(before);
  }

  /** Twice: a wrapped text knows its height only once it has its width. */
  private void layOut() {
    layOut(column);
    layOut(column);
  }

  private static void layOut(Container container) {
    container.doLayout();
    for (Component part : container.getComponents()) {
      if (part instanceof Container inner) {
        layOut(inner);
      }
    }
  }

  private Point resetAt() {
    return SwingUtilities.convertPoint(reset.getParent(), reset.getLocation(), column);
  }

  private void assertNothingMoves(StatusLine line, List<String> keys) {
    Point at = resetAt();
    int height = reset.getHeight();
    int columnHeight = column.getPreferredSize().height;
    for (String key : keys) {
      line.show(text.get(key));
      layOut();

      assertThat(resetAt()).as(key).isEqualTo(at);
      assertThat(reset.getHeight()).as(key).isEqualTo(height);
      assertThat(column.getPreferredSize().height).as(key).isEqualTo(columnHeight);
      assertThat(line.getPreferredSize().height).as(key).isLessThanOrEqualTo(line.getHeight());
    }
    line.show("");
    layOut();
    assertThat(resetAt()).isEqualTo(at);
  }

  @Test
  void nothingMovesAsTheCheckForUpdatesLineChanges() {
    assertNothingMoves(
        checkLine,
        List.of(
            "main.checkingUpdates",
            "main.upToDate",
            "note.couldNotCheckUpdates",
            "main.connectionLost",
            "note.newSetupFile",
            "note.newerVersion"));
  }

  @Test
  void nothingMovesWhenTheResetLineShowsNextToItsButton() {
    assertNothingMoves(resetLine, List.of("settings.reloaded"));
  }

  @Test
  void theResetButtonSaysWhatItDoesInItsTooltip() {
    String says =
        "Downloads every hymn again from the shared library. Unsaved hymn changes are lost.";

    assertThat(reset.getText()).isEqualTo("Reset all local hymn edits");
    assertThat(reset.getToolTipText()).isEqualTo(says);
    assertThat(reset.getAccessibleContext().getAccessibleDescription()).isEqualTo(says);
  }
}
