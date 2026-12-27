package autoppt.app.dialogs;

import autoppt.app.ui.Lines;
import autoppt.app.ui.UiText;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JRootPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * Said once when the saved service couldn't be opened and a new one was started: the line, with OK
 * as the default with the focus; Escape and the close button close it too. A modal dialog over the
 * main window, 440 by 160. Added 2026-12-26, u4-service-builder code-generation, review-02 answers.
 */
public final class ServiceRecoveredDialog {

  private ServiceRecoveredDialog() {}

  /** Opens the dialog after the caller returns. Swing thread only. */
  public static void show(Window owner, String line, UiText text) {
    JDialog[] holder = new JDialog[1];
    Runnable close = () -> holder[0].dispose();
    JDialog dialog = Dialogs.modal(owner, "serviceRecovered", text.get("app.title"), close);
    holder[0] = dialog;
    JButton ok = build(dialog.getRootPane(), line, text, close);
    Dialogs.place(dialog, ok, new Dimension(440, 160));
    SwingUtilities.invokeLater(() -> dialog.setVisible(true));
  }

  /**
   * Puts the line and OK on the root pane, with OK the default and Escape bound to {@code close},
   * and returns OK. It needs no window, so a test can check it.
   */
  static JButton build(JRootPane root, String line, UiText text, Runnable close) {
    JTextArea message = Lines.line("serviceRecovered.line");
    message.setText(line);
    JButton ok = Dialogs.button("serviceRecovered.ok", text.get("button.ok"), close);
    Dialogs.fill(root, message, Dialogs.buttons(ok), ok, close);
    return ok;
  }
}
