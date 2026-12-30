package autoppt.app.dialogs;

import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JRootPane;

/**
 * "Couldn't reload the hymns. Nothing was changed." (U5 frontend-components ReloadFailedDialog, W8
 * step 6): OK is the default, and Escape closes it. Added 2026-12-30, u5-hymns-and-sharing
 * code-generation, Step 17.
 */
final class ReloadFailedDialog {

  private ReloadFailedDialog() {}

  /** Shows the message and waits. Swing thread only. */
  static void show(Window owner, UiText text) {
    JDialog[] holder = new JDialog[1];
    Runnable close = () -> holder[0].dispose();
    JDialog dialog = Dialogs.modal(owner, "reloadFailed", text.get("hymn.reloadAll"), close);
    holder[0] = dialog;
    JButton ok = fill(dialog.getRootPane(), text, close);
    Dialogs.place(dialog, ok, new Dimension(440, 160));
    dialog.setVisible(true);
  }

  /** Builds the message and OK in the root pane, and returns OK, the default. */
  static JButton fill(JRootPane root, UiText text, Runnable close) {
    StatusLine message = new StatusLine("reloadFailed.text");
    message.show(text.get("reload.failed"));
    JButton ok = Dialogs.button("reloadFailed.ok", text.get("button.ok"), close);
    Dialogs.fill(root, message, Dialogs.buttons(ok), ok, close);
    return ok;
  }
}
