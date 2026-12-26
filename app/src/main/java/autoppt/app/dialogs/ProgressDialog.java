package autoppt.app.dialogs;

import autoppt.app.run.ProgressLines;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.ui.Desktops;
import autoppt.app.ui.Lines;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.net.URI;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * The progress dialog of a Make slides run (M4a to M4e, frontend-components ProgressDialog), a thin
 * view over {@link ProgressViewModel}. It is modal over the main window. The first line, each row
 * with its state, the bar and "[n] of [N] rows finished", the summary lines and the buttons all
 * come from the view model's state. During the run every button and Close are off and Escape does
 * nothing; after it Close is the default and Escape closes. Copy link says "Link copied" beside the
 * button. Added 2026-12-25, u4-service-builder code-generation, Step 17.
 *
 * <p>Done and Problem rows have their colour icons, the first line (a stopped run, or no slides
 * made) has the red cross (the line for nothing to make has no icon; Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 12), and a summary line with a leading
 * symbol has its icon. The view model's text is unchanged. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2.
 */
public final class ProgressDialog implements ProgressViewModel.Listener {

  private final ProgressViewModel model;
  private final UiText text;
  private final Path logsFolder;
  private final JDialog dialog;
  private final StatusLine firstLine = new StatusLine("progress.firstLine");
  private final JPanel rows = new JPanel(new GridBagLayout());
  private final JProgressBar bar = new JProgressBar();
  private final JLabel count = new JLabel();

  /**
   * One status line for each summary line, "progress.summary.0" and on. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 2.
   */
  private final JPanel summary = new JPanel();

  private final JButton copySupport;
  private final JButton openLogFolder;
  private final JButton tryAgain;
  private final JButton signInAgain;
  private final JButton openInBrowser;
  private final JButton copyLink;
  private final JLabel linkCopied = new JLabel();
  private final JButton close;

  public ProgressDialog(Window owner, ProgressViewModel model, UiText text, Path logsFolder) {
    this.model = model;
    this.text = text;
    this.logsFolder = logsFolder;
    dialog = Dialogs.modal(owner, "progress", text.get("progress.title"), model::close);
    copySupport =
        Dialogs.button(
            "progress.copySupport", text.get("button.copySupport"), model::copySupportDetails);
    openLogFolder =
        Dialogs.button(
            "progress.openLogFolder", text.get("button.openLogFolder"), model::openLogFolder);
    tryAgain = Dialogs.button("progress.tryAgain", text.get("button.tryAgain"), model::tryAgain);
    signInAgain =
        Dialogs.button(
            "progress.signInAgain", text.get("progress.signInAgain"), model::signInAgain);
    openInBrowser =
        Dialogs.button(
            "progress.openInBrowser", text.get("progress.openInBrowser"), model::openInBrowser);
    copyLink = Dialogs.button("progress.copyLink", text.get("progress.copyLink"), this::copyLink);
    linkCopied.setName("progress.linkCopied");
    close = Dialogs.button("progress.close", text.get("button.close"), model::close);
    bar.setName("progress.bar");
    count.setName("progress.count");
    rows.setName("progress.rows");
    summary.setName("progress.summary");
    summary.setLayout(new BoxLayout(summary, BoxLayout.Y_AXIS));

    JPanel list = new JPanel(new BorderLayout());
    list.add(rows, BorderLayout.NORTH);
    JScrollPane scroll = new JScrollPane(list);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    JPanel counted = new JPanel(new BorderLayout(8, 0));
    counted.add(bar, BorderLayout.CENTER);
    counted.add(count, BorderLayout.EAST);
    JPanel content = new JPanel(new BorderLayout(0, 8));
    content.add(firstLine, BorderLayout.NORTH);
    content.add(scroll, BorderLayout.CENTER);
    JPanel under = new JPanel();
    under.setLayout(new BoxLayout(under, BoxLayout.Y_AXIS));
    under.add(counted);
    under.add(summary);
    content.add(under, BorderLayout.SOUTH);

    JPanel help = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    help.add(copySupport);
    help.add(openLogFolder);
    help.add(tryAgain);
    help.add(signInAgain);
    JPanel link = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    link.add(openInBrowser);
    link.add(copyLink);
    link.add(linkCopied);
    JPanel last = new JPanel(new BorderLayout());
    last.add(link, BorderLayout.CENTER);
    last.add(Dialogs.buttons(close), BorderLayout.EAST);
    JPanel buttons = new JPanel(new BorderLayout(0, 6));
    buttons.add(help, BorderLayout.NORTH);
    buttons.add(last, BorderLayout.SOUTH);

    // Escape goes to the view model, which does nothing while the run goes (R20).
    Dialogs.finish(dialog, content, buttons, close, model::close, null, new Dimension(520, 420));
  }

  /**
   * Shows the dialog. The modal window is made visible after the caller returns, so the run that
   * the main window starts right after opening it is not held up behind the dialog.
   */
  public void show() {
    model.attach(this);
    SwingUtilities.invokeLater(() -> dialog.setVisible(true));
  }

  private void copyLink() {
    if (model.state().copyLink()) {
      model.copyLink();
      linkCopied.setText(text.get("progress.linkCopied"));
    }
  }

  @Override
  public void changed(ProgressViewModel.State state) {
    // The first line is a stopped run or no slides made, both failures, or nothing to make, which
    // is not one and has no icon (Changed 2026-12-25, u4-service-builder code-generation, Step 20
    // feedback 12).
    if (state.nothingToMake()) {
      firstLine.show(state.firstLine());
    } else {
      firstLine.show(state.firstLine(), StatusIcon.PROBLEM);
    }
    rows.removeAll();
    for (int i = 0; i < state.rows().size(); i++) {
      ProgressViewModel.RowLine line = state.rows().get(i);
      GridBagConstraints left = new GridBagConstraints();
      left.gridx = 0;
      left.gridy = i;
      left.anchor = GridBagConstraints.FIRST_LINE_START;
      left.insets = new Insets(1, 0, 1, 16);
      JLabel stateLabel = new JLabel();
      stateLabel.setName("progress.rowState." + i);
      if (line.state() == ProgressViewModel.RowState.PROBLEM) {
        // Problem's text symbol is the warning sign; on the screen it is the red cross.
        StatusLine.label(stateLabel, ProgressLines.state(line), StatusIcon.PROBLEM);
      } else {
        StatusLine.label(stateLabel, ProgressLines.state(line));
      }
      rows.add(stateLabel, left);
      GridBagConstraints right = new GridBagConstraints();
      right.gridx = 1;
      right.gridy = i;
      right.weightx = 1;
      right.fill = GridBagConstraints.HORIZONTAL;
      right.insets = new Insets(1, 0, 1, 0);
      JTextArea name = Lines.line("progress.rowName." + i);
      name.setText(ProgressLines.row(line, text));
      rows.add(name, right);
    }
    rows.revalidate();
    rows.repaint();
    bar.setMaximum(Math.max(1, state.totalRows()));
    bar.setValue(state.finishedRows());
    count.setText(state.count());
    summary.removeAll();
    for (int i = 0; i < state.summaryLines().size(); i++) {
      StatusLine noted = new StatusLine("progress.summary." + i);
      noted.show(state.summaryLines().get(i));
      summary.add(noted);
    }
    summary.setVisible(!state.summaryLines().isEmpty());
    boolean ended = !state.running();
    copySupport.setVisible(state.copySupportDetails());
    openLogFolder.setVisible(state.openLogFolder());
    tryAgain.setVisible(state.tryAgain());
    signInAgain.setVisible(state.signInAgain());
    openInBrowser.setEnabled(state.openInBrowser());
    copyLink.setEnabled(state.copyLink());
    linkCopied.setVisible(state.copyLink());
    close.setEnabled(state.close());
    if (ended && state.close()) {
      close.requestFocusInWindow();
    }
    dialog.revalidate();
    dialog.repaint();
  }

  @Override
  public void openLink(URI link) {
    Desktops.browse(link);
  }

  @Override
  public void copy(String copied) {
    Desktops.copy(copied);
  }

  @Override
  public void openLogFolder() {
    Desktops.open(logsFolder);
  }

  @Override
  public void close() {
    dialog.dispose();
  }
}
