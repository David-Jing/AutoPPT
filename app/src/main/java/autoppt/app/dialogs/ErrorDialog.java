package autoppt.app.dialogs;

import autoppt.app.error.ErrorViewModel;
import autoppt.app.ui.Desktops;
import autoppt.app.ui.Lines;
import autoppt.app.ui.StatusIcon;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import autoppt.core.errors.ErrorModel;
import java.awt.Dimension;
import java.awt.Window;
import java.nio.file.Path;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * The error dialog (M5, frontend-components ErrorDialog, R28), a thin view over {@link
 * ErrorViewModel}: the plain summary with the red cross in place of its warning sign, the line
 * saying what to try, and Copy details for support, Open log folder and OK, the default; Escape
 * closes it. The support text is unchanged. Added 2026-12-25, u4-service-builder code-generation,
 * Step 17. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2.
 */
public final class ErrorDialog implements ErrorViewModel.Listener {

  private final JDialog dialog;
  private final Path logsFolder;

  private ErrorDialog(
      Window owner, ErrorModel.Problem problem, String supportText, UiText text, Path logsFolder) {
    this.logsFolder = logsFolder;
    ErrorViewModel model = new ErrorViewModel(problem, supportText, this);
    dialog = Dialogs.modal(owner, "error", text.get("error.title"), model::ok);
    StatusLine summary = new StatusLine("error.summary");
    summary.show(model.state().summary(), StatusIcon.PROBLEM);
    JTextArea whatToTry = Lines.line("error.whatToTry");
    whatToTry.setText(model.state().whatToTry());
    JPanel content = new JPanel();
    content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
    content.add(summary);
    content.add(whatToTry);
    JButton copy =
        Dialogs.button(
            "error.copySupport", text.get("button.copySupport"), model::copySupportDetails);
    JButton log =
        Dialogs.button(
            "error.openLogFolder", text.get("button.openLogFolder"), model::openLogFolder);
    JButton ok = Dialogs.button("error.ok", text.get("button.ok"), model::ok);
    Dialogs.finish(
        dialog,
        content,
        Dialogs.buttons(copy, log, ok),
        ok,
        model::ok,
        ok,
        new Dimension(480, 200));
  }

  /**
   * Opens the dialog for the problem. It is made visible after the caller returns, so the work that
   * reported the problem (a save, a run's end) finishes first.
   */
  public static void show(
      Window owner, ErrorModel.Problem problem, String supportText, UiText text, Path logsFolder) {
    ErrorDialog error = new ErrorDialog(owner, problem, supportText, text, logsFolder);
    SwingUtilities.invokeLater(() -> error.dialog.setVisible(true));
  }

  @Override
  public void copy(String text) {
    Desktops.copy(text);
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
