package autoppt.app.ui;

import java.awt.Desktop;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The few things a screen asks of the computer: open a link in the default browser, open a folder
 * in the file browser, and put text on the clipboard. A failure is logged with the exception class
 * only, never a value. Added 2026-12-25, u4-service-builder code-generation, Step 17.
 */
public final class Desktops {

  private static final Logger LOG = LoggerFactory.getLogger(Desktops.class);

  private Desktops() {}

  /** Opens the link in the default browser; the link stays on screen with Copy link if it fails. */
  public static void browse(URI address) {
    try {
      if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(address);
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("open link failed class={}", e.getClass().getName());
    }
  }

  /** Opens the folder in the system's file browser (FR15.2, Open log folder). */
  public static void open(Path folder) {
    try {
      if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
        Desktop.getDesktop().open(folder.toFile());
      }
    } catch (IOException | RuntimeException e) {
      LOG.warn("open folder failed class={}", e.getClass().getName());
    }
  }

  /** Puts the text on the system clipboard. */
  public static void copy(String text) {
    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
  }
}
