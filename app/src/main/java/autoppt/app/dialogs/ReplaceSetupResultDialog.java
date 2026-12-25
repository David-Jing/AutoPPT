package autoppt.app.dialogs;

import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.SwingUtilities;

/**
 * The result of Replace setup file (M8c, frontend-components ReplaceSetupResultDialog): "✔ Setup
 * file replaced." or the plain reason from the checks, with OK as the default; Escape closes it.
 * The line comes from {@code SettingsViewModel}, and its ✔ or ⚠ shows as a colour icon. Added
 * 2026-12-25, u4-service-builder code-generation, Step 17. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 2.
 */
public final class ReplaceSetupResultDialog {

  private ReplaceSetupResultDialog() {}

  /** Opens the dialog after the caller returns. Swing thread only. */
  public static void show(Window owner, String line, UiText text) {
    JDialog[] holder = new JDialog[1];
    Runnable close = () -> holder[0].dispose();
    JDialog dialog = Dialogs.modal(owner, "replaceResult", text.get("replace.title"), close);
    holder[0] = dialog;
    StatusLine message = new StatusLine("replaceResult.line");
    message.show(line);
    JButton ok = Dialogs.button("replaceResult.ok", text.get("button.ok"), close);
    Dialogs.finish(dialog, message, Dialogs.buttons(ok), ok, close, ok, new Dimension(440, 160));
    SwingUtilities.invokeLater(() -> dialog.setVisible(true));
  }
}
