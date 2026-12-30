package autoppt.app.dialogs;

import autoppt.app.main.MainWindowViewModel.HymnProblem;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JRootPane;

/**
 * "Hymn not saved" or "Hymn not deleted" (U5 frontend-components HymnProblemDialog, R10): the
 * problem's text, and Close and Check for updates, the default, when someone else was first, else
 * OK. Escape closes it. The caller then gives the focus back to the button that started the action.
 * Added 2026-12-30, u5-hymns-and-sharing code-generation, Step 15.
 */
public final class HymnProblemDialog {

  private HymnProblemDialog() {}

  /** Shows the problem and waits; true when Check for updates was chosen. Swing thread only. */
  public static boolean show(Window owner, UiText text, HymnProblem problem) {
    boolean[] check = {false};
    JDialog[] holder = new JDialog[1];
    Runnable close = () -> holder[0].dispose();
    JDialog dialog = Dialogs.modal(owner, "hymn.problem", problem.title(), close);
    holder[0] = dialog;
    JButton focus =
        fill(
            dialog.getRootPane(),
            text,
            problem,
            close,
            () -> {
              check[0] = true;
              dialog.dispose();
            });
    Dialogs.place(dialog, focus, new Dimension(440, 200));
    dialog.setVisible(true);
    return check[0];
  }

  /** Builds the text and the buttons in the root pane, and returns the default button. */
  static JButton fill(
      JRootPane root, UiText text, HymnProblem problem, Runnable close, Runnable checkForUpdates) {
    StatusLine message = new StatusLine("hymn.problem.text");
    message.show(problem.message());
    if (problem.checkForUpdates()) {
      JButton no = Dialogs.button("hymn.problem.close", text.get("button.close"), close);
      JButton yes =
          Dialogs.button(
              "hymn.problem.checkForUpdates",
              text.get("settings.checkForUpdates"),
              checkForUpdates);
      Dialogs.fill(root, message, Dialogs.buttons(no, yes), yes, close);
      return yes;
    }
    JButton ok = Dialogs.button("hymn.problem.ok", text.get("button.ok"), close);
    Dialogs.fill(root, message, Dialogs.buttons(ok), ok, close);
    return ok;
  }
}
