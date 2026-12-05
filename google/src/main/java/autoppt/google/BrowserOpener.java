package autoppt.google;

import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

/** Opens an address in the system browser; injected so the sign-in is tested without one. */
@FunctionalInterface
public interface BrowserOpener {

  void open(URI address) throws IOException;

  /** The system browser through {@link Desktop#browse}. */
  static BrowserOpener desktop() {
    return address -> {
      if (!Desktop.isDesktopSupported()
          || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        throw new IOException("no system browser");
      }
      Desktop.getDesktop().browse(address);
    };
  }
}
