package autoppt.app.dialogs;

import autoppt.app.run.ProgressLines;
import autoppt.app.run.ProgressViewModel;
import autoppt.app.ui.Desktops;
import autoppt.app.ui.Lines;
import autoppt.app.ui.SettingText;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.app.ui.WidthFollowingPanel;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Window;
import java.net.URI;
import java.nio.file.Path;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;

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
 * u4-service-builder code-generation, Step 20 feedback 12), and every summary line has the amber
 * warning icon, with its text wrapping beside it (Changed 2026-12-26, u4-service-builder
 * code-generation, Step 20 feedback 23). The view model's text is unchanged. Changed 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 2. The word of every row's state starts at
 * the same place (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
 *
 * <p>Every notice has one place, under the bar and its count: the first line, then the summary
 * lines, with a gap above the block when it holds any line. Nothing is above the rows. Changed
 * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24.
 *
 * <p>After its state, a row reads like a line of the slide list: the name at the left and the
 * setting at the right, with any reason or instruction under them. Changed 2026-12-26,
 * u4-service-builder code-generation, Step 20 feedback 25.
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
   * Between the bar and the notices under it. Changed 2026-12-26, u4-service-builder
   * code-generation, Step 20 feedback 24.
   */
  private static final int NOTICES_GAP = 12;

  /**
   * Between one notice line and the next. Added 2026-12-26, u4-service-builder code-generation,
   * Step 20 feedback 24.
   */
  private static final int LINE_GAP = 5;

  /**
   * One status line for each summary line, "progress.summary.0" and on. Changed 2026-12-25,
   * u4-service-builder code-generation, Step 20 feedback 2.
   */
  private final JPanel summary = new JPanel();

  /**
   * The first line, then the summary lines. Added 2026-12-26, u4-service-builder code-generation,
   * Step 20 feedback 24.
   */
  private final JPanel notices = new JPanel();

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
    notices.setName("progress.notices");
    notices.setLayout(new BoxLayout(notices, BoxLayout.Y_AXIS));

    // As wide as the dialog leaves it, so long row names wrap: the list scrolls only up and down
    // (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21).
    JPanel list = new WidthFollowingPanel(new BorderLayout());
    list.add(rows, BorderLayout.NORTH);
    JScrollPane scroll = new JScrollPane(list);
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    JPanel content = content(scroll, bar, count, notices);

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

  /**
   * A row's state in the left column: the word, after the colour icon of Done or Problem, else
   * after a cell of the same size holding the state's text symbol (nothing for Waiting), so every
   * word starts at the same place. Added 2026-12-25, u4-service-builder code-generation, Step 20
   * review fixes.
   */
  static void showState(JLabel label, ProgressViewModel.RowLine line) {
    if (line.state() == ProgressViewModel.RowState.PROBLEM) {
      // Problem's text symbol is the warning sign; on the screen it is the red cross.
      StatusLine.label(label, ProgressLines.state(line), StatusIcon.PROBLEM);
    } else {
      StatusLine.label(label, ProgressLines.state(line));
    }
    if (label.getIcon() == null) {
      label.setIcon(new SymbolCell(line.symbol(), Math.round(label.getFont().getSize2D())));
      label.setText(line.word());
    }
  }

  /**
   * A row after its state: the name at the left, wrapping in a narrow dialog, and the setting at
   * the right edge of the first line, muted and cut as in the slide list ({@link SettingText}). The
   * reason of a Problem row goes under them. A screen reader hears the state, the name and the
   * whole setting. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 25.
   * Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 26-27: no To do rows.
   */
  static JPanel rowBody(ProgressViewModel.RowLine line, int index, UiText text) {
    JPanel body = new JPanel(new BorderLayout(8, 0));
    body.setName("progress.row." + index);
    body.setOpaque(false);
    JTextArea name = Lines.line("progress.rowName." + index);
    name.setText(line.name());
    body.add(name, BorderLayout.CENTER);
    if (!line.summary().isEmpty()) {
      JLabel setting = new JLabel(SettingText.shortened(line.summary()));
      setting.setName("progress.rowSetting." + index);
      setting.setVerticalAlignment(SwingConstants.TOP);
      // Against the dialog's own background, which the slide list's white is not.
      setting.setForeground(
          SettingText.muted(
              UIManager.getColor("Label.foreground"), UIManager.getColor("Panel.background")));
      setting.getAccessibleContext().setAccessibleName(line.summary());
      body.add(setting, BorderLayout.EAST);
    }
    if (!line.detail().isEmpty()) {
      JTextArea detail = Lines.line("progress.rowDetail." + index);
      detail.setText(line.detail());
      body.add(detail, BorderLayout.SOUTH);
    }
    body.getAccessibleContext().setAccessibleName(ProgressLines.spoken(line, text));
    return body;
  }

  /**
   * A symbol drawn in a square as large as a status icon, in the label's font and colour. Added
   * 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  private record SymbolCell(String symbol, int size) implements Icon {
    @Override
    public void paintIcon(Component component, Graphics graphics, int x, int y) {
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        g.setRenderingHint(
            RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(component.getFont());
        g.setColor(component.getForeground());
        FontMetrics metrics = g.getFontMetrics();
        g.drawString(
            symbol,
            x + (size - metrics.stringWidth(symbol)) / 2,
            y + (size - metrics.getHeight()) / 2 + metrics.getAscent());
      } finally {
        g.dispose();
      }
    }

    @Override
    public int getIconWidth() {
      return size;
    }

    @Override
    public int getIconHeight() {
      return size;
    }
  }

  /**
   * The dialog's content: the rows, which take the spare height, and under them the bar with its
   * count, then the notices. Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback
   * 24.
   */
  static JPanel content(Component rows, JProgressBar bar, JLabel count, JPanel notices) {
    JPanel counted = new JPanel(new BorderLayout(8, 0));
    counted.add(bar, BorderLayout.CENTER);
    counted.add(count, BorderLayout.EAST);
    JPanel under = new JPanel();
    under.setLayout(new BoxLayout(under, BoxLayout.Y_AXIS));
    under.add(counted);
    under.add(notices);
    JPanel content = new JPanel(new BorderLayout(0, 8));
    content.add(rows, BorderLayout.CENTER);
    content.add(under, BorderLayout.SOUTH);
    return content;
  }

  /**
   * Fills the notices: the first line, then the summary lines. The first line is a stopped run or
   * no slides made, both failures with the red cross, or nothing to make, which is not one and has
   * no icon (feedback 12). The block is hidden, gap and all, with neither. Added 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 24.
   */
  static void showNotices(
      JPanel notices,
      StatusLine firstLine,
      String first,
      boolean nothingToMake,
      JPanel summary,
      List<String> lines) {
    if (nothingToMake) {
      firstLine.show(first);
    } else {
      firstLine.show(first, StatusIcon.PROBLEM);
    }
    showSummary(summary, lines);
    notices.removeAll();
    notices.add(firstLine);
    if (firstLine.isVisible() && summary.isVisible()) {
      notices.add(Box.createVerticalStrut(LINE_GAP));
    }
    notices.add(summary);
    notices.setBorder(BorderFactory.createEmptyBorder(NOTICES_GAP, 0, 0, 0));
    notices.setVisible(firstLine.isVisible() || summary.isVisible());
  }

  /**
   * One status line for each summary line, each after the amber warning icon, whatever symbol it
   * starts with; its later lines start under its first one. The panel is hidden with no lines.
   * Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 23. A gap separates the
   * lines (Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 24).
   */
  static void showSummary(JPanel summary, List<String> lines) {
    summary.removeAll();
    for (int i = 0; i < lines.size(); i++) {
      if (i > 0) {
        summary.add(Box.createVerticalStrut(LINE_GAP));
      }
      StatusLine noted = new StatusLine("progress.summary." + i);
      noted.showDecorated(lines.get(i), StatusIcon.WARNING);
      summary.add(noted);
    }
    summary.setVisible(!lines.isEmpty());
  }

  private void copyLink() {
    if (model.state().copyLink()) {
      model.copyLink();
      linkCopied.setText(text.get("progress.linkCopied"));
    }
  }

  @Override
  public void changed(ProgressViewModel.State state) {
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
      showState(stateLabel, line);
      rows.add(stateLabel, left);
      GridBagConstraints right = new GridBagConstraints();
      right.gridx = 1;
      right.gridy = i;
      right.weightx = 1;
      right.fill = GridBagConstraints.HORIZONTAL;
      right.insets = new Insets(1, 0, 1, 0);
      rows.add(rowBody(line, i, text), right);
    }
    rows.revalidate();
    rows.repaint();
    bar.setMaximum(Math.max(1, state.totalRows()));
    bar.setValue(state.finishedRows());
    count.setText(state.count());
    showNotices(
        notices,
        firstLine,
        state.firstLine(),
        state.nothingToMake(),
        summary,
        state.summaryLines());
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
