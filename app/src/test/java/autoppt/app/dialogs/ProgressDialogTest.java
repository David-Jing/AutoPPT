package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.run.ProgressViewModel;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.StatusLine;
import autoppt.core.model.RowId;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * The state column and the notices of the progress dialog, with no window. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 review fixes; written before the code. The notices'
 * tests were written after the code (Changed 2026-12-26, u4-service-builder code-generation, Step
 * 20 feedback 23 and 24).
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

  /**
   * The dialog's content under a plain rows area, laid out with no window. Added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 24.
   */
  private record Shown(
      JPanel content, JProgressBar bar, JPanel notices, StatusLine first, JPanel summary) {

    /** Where the part's top edge is in the content. */
    int top(Component part) {
      return SwingUtilities.convertPoint(part.getParent(), part.getLocation(), content).y;
    }

    int bottom(Component part) {
      return top(part) + part.getHeight();
    }

    void show(String firstLine, boolean nothingToMake, List<String> lines) {
      ProgressDialog.showNotices(notices, first, firstLine, nothingToMake, summary, lines);
      content.setSize(520, 400);
      forgetSizes(content);
      layOut(content);
    }
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24. */
  private static Shown shownContent(String firstLine, boolean nothingToMake, List<String> lines) {
    JPanel notices = new JPanel();
    notices.setLayout(new BoxLayout(notices, BoxLayout.Y_AXIS));
    JPanel summary = new JPanel();
    summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));
    JProgressBar bar = new JProgressBar();
    JPanel content =
        ProgressDialog.content(new JPanel(), bar, new JLabel("1 of 1 rows finished"), notices);
    Shown shown = new Shown(content, bar, notices, new StatusLine("progress.firstLine"), summary);
    shown.show(firstLine, nothingToMake, lines);
    return shown;
  }

  /**
   * Drops every layout's cached sizes: with no window, a change inside a panel is not passed up to
   * the panels around it.
   */
  private static void forgetSizes(Container container) {
    container.invalidate();
    for (Component part : container.getComponents()) {
      if (part instanceof Container inner) {
        forgetSizes(inner);
      }
    }
  }

  /** Lays out the container and all inside it, which {@code validate} skips with no window. */
  private static void layOut(Container container) {
    container.doLayout();
    for (Component part : container.getComponents()) {
      if (part instanceof Container inner) {
        layOut(inner);
      }
    }
  }

  private static JLabel mark(StatusLine line) {
    return (JLabel) ((BorderLayout) line.getLayout()).getLayoutComponent(BorderLayout.WEST);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24. */
  @Test
  void theFirstLineSitsBelowTheBarAndAboveTheSummaryLinesAndNothingIsAboveTheRows() {
    Shown shown =
        shownContent("\u26a0 The run stopped: No internet", false, List.of("First.", "Second."));

    BorderLayout layout = (BorderLayout) shown.content().getLayout();
    assertThat(layout.getLayoutComponent(BorderLayout.NORTH)).isNull();
    Component first = shown.summary().getComponent(0);
    Component second = shown.summary().getComponent(2);
    assertThat(shown.first().getHeight()).isPositive();
    assertThat(shown.top(shown.first())).isEqualTo(shown.bottom(shown.bar()) + 12);
    assertThat(shown.top(first) - shown.bottom(shown.first())).isBetween(4, 6);
    assertThat(shown.top(second) - shown.bottom(first)).isBetween(4, 6);
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24. */
  @Test
  void theGapShowsWithAnyNoticeLineAndIsHiddenWithNone() {
    Shown shown = shownContent("\u26a0 No slides were made.", false, List.of());
    assertThat(shown.notices().isVisible()).isTrue();
    assertThat(shown.summary().isVisible()).isFalse();
    assertThat(shown.top(shown.first())).isEqualTo(shown.bottom(shown.bar()) + 12);

    shown.show("", false, List.of("First."));
    assertThat(shown.notices().isVisible()).isTrue();
    assertThat(shown.first().isVisible()).isFalse();
    assertThat(shown.top(shown.summary().getComponent(0)))
        .isEqualTo(shown.bottom(shown.bar()) + 12);

    shown.show("\u26a0 The run stopped: No internet", false, List.of("First."));
    assertThat(shown.notices().isVisible()).isTrue();
    assertThat(shown.notices().getInsets().top).isEqualTo(12);

    shown.show("", false, List.of());
    assertThat(shown.notices().isVisible()).isFalse();
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24. */
  @Test
  void theFirstLineHasTheRedCrossForAStoppedRunAndNoIconForNothingToMake() {
    Shown shown = shownContent("\u26a0 The run stopped: No internet", false, List.of());
    JLabel mark = mark(shown.first());
    assertThat(mark.isVisible()).isTrue();
    assertThat(mark.getIcon())
        .isEqualTo(StatusIcon.PROBLEM.sized(shown.first().getComponent(1).getFont()));
    assertThat(shown.first().getAccessibleContext().getAccessibleName())
        .endsWith(" The run stopped: No internet")
        .doesNotContain("\u26a0");

    shown.show("Nothing to make: every row is empty.", true, List.of());

    assertThat(mark.isVisible()).isFalse();
    assertThat(mark.getIcon()).isNull();
    assertThat(shown.first().getAccessibleContext().getAccessibleName())
        .isEqualTo("Nothing to make: every row is empty.");
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23. */
  @Test
  void aTrashNoticeStandsBelowAGapWithTheWarningIconAtItsLeftAndItsTextWrappingBesideIt() {
    String trashed =
        "Last week's slides ('Sunday') were moved to the Trash. You can restore them from there"
            + " for 30 days.";

    Shown shown = shownContent("", false, List.of(trashed));
    JPanel summary = shown.summary();

    assertThat(summary.isVisible()).isTrue();
    assertThat(shown.notices().getInsets().top).isEqualTo(12);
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
  void aSummaryLineWithItsOwnSymbolHasOneIconAndNoLinesShowNothing() {
    JPanel summary = summaryOf(List.of("\u2714 First.", "\u26a0 Second."));

    // The gaps between the lines are not lines (Changed 2026-12-26, u4-service-builder
    // code-generation, Step 20 feedback 24).
    assertThat(summary.getComponents())
        .filteredOn(part -> part instanceof StatusLine)
        .extracting(part -> part.getAccessibleContext().getAccessibleName())
        .containsExactly("First.", "Second.");

    ProgressDialog.showSummary(summary, List.of());

    assertThat(summary.getComponentCount()).isZero();
    assertThat(summary.isVisible()).isFalse();
  }
}
