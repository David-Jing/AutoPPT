package autoppt.app.dialogs;

import autoppt.app.ui.Lines;
import autoppt.app.ui.UiText;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JTextArea;

/**
 * The New service confirmation (M7, frontend-components ConfirmDialog, R3): "Start a new service?"
 * as its title, "Everything typed in this service will be cleared.", and Cancel, the default with
 * the focus, and New service. Escape and the close button cancel. Added 2026-12-25,
 * u4-service-builder code-generation, Step 17.
 */
public final class ConfirmDialog {

  private ConfirmDialog() {}

  /** Asks and waits; true only when New service was chosen. Swing thread only. */
  public static boolean confirmNewService(Window owner, UiText text) {
    boolean[] confirmed = {false};
    JDialog[] holder = new JDialog[1];
    Runnable cancel = () -> holder[0].dispose();
    JDialog dialog =
        Dialogs.modal(owner, "confirm.newService", text.get("confirm.newServiceTitle"), cancel);
    holder[0] = dialog;
    JTextArea message = Lines.line("confirm.text");
    message.setText(text.get("confirm.newServiceText"));
    JButton no = Dialogs.button("confirm.cancel", text.get("confirm.cancel"), cancel);
    JButton yes =
        Dialogs.button(
            "confirm.newServiceButton",
            text.get("confirm.newService"),
            () -> {
              confirmed[0] = true;
              dialog.dispose();
            });
    Dialogs.finish(
        dialog, message, Dialogs.buttons(no, yes), no, cancel, no, new Dimension(420, 160));
    dialog.setVisible(true);
    return confirmed[0];
  }
}
