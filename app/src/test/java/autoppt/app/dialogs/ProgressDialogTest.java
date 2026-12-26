package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.run.ProgressViewModel;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.StatusLine;
import autoppt.core.model.RowId;
import java.awt.BorderLayout;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import org.junit.jupiter.api.Test;

/**
 * The state column and the summary lines of the progress dialog, with no window. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 review fixes; written before the code. The summary
 * lines' tests were written after the code (Changed 2026-12-26, u4-service-builder code-generation,
 * Step 20 feedback 23).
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

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23. */
  private static JPanel summaryOf(List<String> lines) {
    JPanel summary = new JPanel();
    summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));
    ProgressDialog.showSummary(summary, lines);
    return summary;
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23. */
  @Test
  void aTrashNoticeStandsBelowAGapWithTheWarningIconAtItsLeftAndItsTextWrappingBesideIt() {
    String trashed =
        "Last week's slides ('Sunday') were moved to the Trash. You can restore them from there"
            + " for 30 days.";

    JPanel summary = summaryOf(List.of(trashed));

    assertThat(summary.isVisible()).isTrue();
    assertThat(summary.getInsets().top).isEqualTo(12);
    StatusLine line = (StatusLine) summary.getComponent(0);
    BorderLayout layout = (BorderLayout) line.getLayout();
    JLabel mark = (JLabel) layout.getLayoutComponent(BorderLayout.WEST);
    JTextArea text = (JTextArea) layout.getLayoutComponent(BorderLayout.CENTER);
    line.setSize(300, 100);
    line.doLayout();
    assertThat(mark.isVisible()).isTrue();
    assertThat(mark.getIcon()).isEqualTo(StatusIcon.WARNING.sized(text.getFont()));
    assertThat(mark.getVerticalAlignment()).isEqualTo(SwingConstants.TOP);
    assertThat(text.getX()).isEqualTo(mark.getX() + mark.getWidth() + 6);
    assertThat(text.getY()).isEqualTo(mark.getY());
    assertThat(text.getLineWrap()).isTrue();
    assertThat(text.getText()).isEqualTo(trashed);
    assertThat(line.getAccessibleContext().getAccessibleName()).isEqualTo(trashed);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23. */
  @Test
  void aSummaryLineWithItsOwnSymbolHasOneIconAndNoLinesHaveNeitherIconNorGap() {
    JPanel summary = summaryOf(List.of("\u2714 First.", "\u26a0 Second."));

    assertThat(summary.getComponents())
        .extracting(part -> ((StatusLine) part).getAccessibleContext().getAccessibleName())
        .containsExactly("First.", "Second.");

    ProgressDialog.showSummary(summary, List.of());

    assertThat(summary.getComponentCount()).isZero();
    assertThat(summary.isVisible()).isFalse();
  }
}
