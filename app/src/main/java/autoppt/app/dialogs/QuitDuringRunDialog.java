package autoppt.app.dialogs;

import autoppt.app.ui.Lines;
import autoppt.app.ui.UiText;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JTextArea;

/**
 * The question when the app is quit while Make slides runs (R31, frontend-components
 * QuitDuringRunDialog): "Slides are being made. Quit anyway?", with Keep making slides, the default
 * with the focus, and Quit anyway. Escape and the close button keep making slides, which changes
 * nothing. A modal dialog over whichever window is in front, 440 by 160. Added 2026-12-25,
 * u4-service-builder code-generation, Step 17.
 */
public final class QuitDuringRunDialog {

  private QuitDuringRunDialog() {}

  /** Asks and waits; true only when Quit anyway was chosen. Swing thread only. */
  public static boolean quitAnyway(Window owner, UiText text) {
    boolean[] quit = {false};
    JDialog[] holder = new JDialog[1];
    Runnable keep = () -> holder[0].dispose();
    JDialog dialog = Dialogs.modal(owner, "quitDuringRun", text.get("app.title"), keep);
    holder[0] = dialog;
    JTextArea message = Lines.line("quit.text");
    message.setText(text.get("quit.text"));
    JButton keepMaking = Dialogs.button("quit.keep", text.get("quit.keep"), keep);
    JButton quitAnyway =
        Dialogs.button(
            "quit.anyway",
            text.get("quit.anyway"),
            () -> {
              quit[0] = true;
              dialog.dispose();
            });
    Dialogs.finish(
        dialog,
        message,
        Dialogs.buttons(keepMaking, quitAnyway),
        keepMaking,
        keep,
        keepMaking,
        new Dimension(440, 160));
    dialog.setVisible(true);
    return quit[0];
  }
}
