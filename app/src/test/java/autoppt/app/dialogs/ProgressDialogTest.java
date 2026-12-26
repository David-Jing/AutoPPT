package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.run.ProgressViewModel;
import autoppt.app.ui.StatusIcon;
import autoppt.core.model.RowId;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.Icon;
import javax.swing.JLabel;
import org.junit.jupiter.api.Test;

/**
 * The state column of the progress dialog, with no window. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 review fixes; written before the code.
 */
class ProgressDialogTest {

  private static JLabel shown(ProgressViewModel.RowState state, String word) {
    JLabel label = new JLabel();
    ProgressDialog.showState(
        label,
        new ProgressViewModel.RowLine(
            new RowId("r"), state, state.symbol, word, "Offering", "", ""));
    return label;
  }

  /** Whether the icon paints anything at all. */
  private static boolean paints(Icon icon) {
    BufferedImage image =
        new BufferedImage(icon.getIconWidth(), icon.getIconHeight(), BufferedImage.TYPE_INT_ARGB);
    Graphics2D graphics = image.createGraphics();
    icon.paintIcon(new JLabel(), graphics, 0, 0);
    graphics.dispose();
    for (int x = 0; x < image.getWidth(); x++) {
      for (int y = 0; y < image.getHeight(); y++) {
        if ((image.getRGB(x, y) >>> 24) != 0) {
          return true;
        }
      }
    }
    return false;
  }

  @Test
  void theWordOfEveryStateStartsAtTheSamePlace() {
    List<Integer> starts = new ArrayList<>();
    for (ProgressViewModel.RowState state : ProgressViewModel.RowState.values()) {
      JLabel label = shown(state, "Word");

      assertThat(label.getText()).as("%s", state).isEqualTo("Word");
      assertThat(label.getIcon()).as("%s", state).isNotNull();
      starts.add(label.getIcon().getIconWidth() + label.getIconTextGap());
    }

    assertThat(starts).containsOnly(starts.getFirst());
  }

  @Test
  void doneAndProblemKeepTheirIconsWaitingIsBlankAndInProgressKeepsItsMark() {
    JLabel done = shown(ProgressViewModel.RowState.DONE, "Done");
    assertThat(done.getIcon()).isEqualTo(StatusIcon.DONE.sized(done.getFont()));
    JLabel problem = shown(ProgressViewModel.RowState.PROBLEM, "Problem");
    assertThat(problem.getIcon()).isEqualTo(StatusIcon.PROBLEM.sized(problem.getFont()));

    assertThat(paints(shown(ProgressViewModel.RowState.WAITING, "Waiting").getIcon())).isFalse();
    assertThat(paints(shown(ProgressViewModel.RowState.IN_PROGRESS, "In progress").getIcon()))
        .isTrue();
  }
}
