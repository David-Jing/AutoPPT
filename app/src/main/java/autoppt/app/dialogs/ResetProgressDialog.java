package autoppt.app.dialogs;

import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;

/**
 * "Resetting local hymn edits": the download's progress over Settings. Close is off and Escape and
 * the close button do nothing; it closes by itself when the download ends. It follows Settings'
 * state, as {@link LibraryDownloadDialog} follows the main window's.
 */
final class ResetProgressDialog {

  private static final int STEPS = 1000;

  private final Window owner;
  private final UiText text;
  private final JProgressBar bar = new JProgressBar(0, STEPS);
  private JDialog dialog;

  ResetProgressDialog(Window owner, UiText text) {
    this.owner = owner;
    this.text = text;
    bar.setName("resetProgress.bar");
  }

  /** Shows, moves or closes the dialog as the reset goes. Swing thread only. */
  void update(boolean resetting, double progress) {
    if (!resetting) {
      if (dialog != null) {
        dialog.dispose();
        dialog = null;
      }
      return;
    }
    bar.setValue((int) Math.round(Math.max(0, Math.min(1, progress)) * STEPS));
    if (dialog != null) {
      return;
    }
    dialog = Dialogs.modal(owner, "resetProgress", text.get("hymnReset.title"), () -> {});
    fill(dialog.getRootPane(), text, bar);
    Dialogs.place(dialog, null, new Dimension(440, 200));
    JDialog opening = dialog;
    // Made visible after the caller returns, so the download's own events keep flowing.
    SwingUtilities.invokeLater(
        () -> {
          if (opening == dialog) {
            opening.setVisible(true);
          }
        });
  }

  /** Builds the words, the bar and the Close button, off, with no default and no Escape. */
  static JButton fill(JRootPane root, UiText text, JProgressBar bar) {
    // The bar is kept from one reset to the next, and a theme switch does not reach it between.
    bar.updateUI();
    JLabel message = new JLabel(text.get("hymnReset.downloading"));
    message.setName("resetProgress.text");
    JPanel content = new JPanel(new BorderLayout(0, 8));
    JPanel words = new JPanel(new BorderLayout(0, 8));
    words.add(message, BorderLayout.NORTH);
    words.add(bar, BorderLayout.CENTER);
    // At the top, so the bar keeps its own height.
    content.add(words, BorderLayout.NORTH);
    JButton close = Dialogs.button("resetProgress.close", text.get("button.close"), () -> {});
    close.setEnabled(false);
    Dialogs.fill(root, content, Dialogs.buttons(close), null, null);
    return close;
  }
}
