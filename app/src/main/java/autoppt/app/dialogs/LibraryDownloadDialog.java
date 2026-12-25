package autoppt.app.dialogs;

import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Window;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.SwingUtilities;

/**
 * The full download that Check for updates may need (W8 step 2, frontend-components
 * LibraryDownloadDialog): "Downloading the shared library…" with a progress bar by bytes read and
 * no buttons. Escape and the close button do nothing; it closes when the download ends. It follows
 * the main window's state ({@code downloading}, {@code downloadProgress}). Added 2026-12-25,
 * u4-service-builder code-generation, Step 17.
 */
public final class LibraryDownloadDialog {

  private static final int STEPS = 1000;

  private final Window owner;
  private final UiText text;
  private final JProgressBar bar = new JProgressBar(0, STEPS);
  private JDialog dialog;

  public LibraryDownloadDialog(Window owner, UiText text) {
    this.owner = owner;
    this.text = text;
    bar.setName("libraryDownload.bar");
  }

  /** Shows, moves or closes the dialog as the download goes. Swing thread only. */
  public void update(boolean downloading, double progress) {
    if (!downloading) {
      if (dialog != null) {
        dialog.dispose();
        dialog = null;
      }
      return;
    }
    if (dialog == null) {
      dialog = build();
      JDialog opening = dialog;
      // Made visible after the caller returns, so the download's own events keep flowing.
      SwingUtilities.invokeLater(
          () -> {
            if (opening == dialog) {
              opening.setVisible(true);
            }
          });
    }
    bar.setValue((int) Math.round(Math.max(0, Math.min(1, progress)) * STEPS));
  }

  private JDialog build() {
    JDialog built = Dialogs.modal(owner, "libraryDownload", text.get("app.title"), () -> {});
    JLabel message = new JLabel(text.get("library.downloading"));
    message.setName("libraryDownload.text");
    JPanel content = new JPanel(new BorderLayout(0, 8));
    content.add(message, BorderLayout.NORTH);
    content.add(bar, BorderLayout.CENTER);
    Dialogs.finish(built, content, null, null, null, null, new Dimension(400, 130));
    return built;
  }
}
