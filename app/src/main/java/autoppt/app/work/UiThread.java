package autoppt.app.work;

import javax.swing.SwingUtilities;

/**
 * The thread every screen event runs on. In the app it is the Swing event thread; a test gives its
 * own, so view models run without Swing (performance-design D1).
 */
@FunctionalInterface
public interface UiThread {

  /** Runs the event later on the UI thread, in the order posted. */
  void post(Runnable event);

  /** The Swing event thread, through {@link SwingUtilities#invokeLater}. */
  static UiThread swing() {
    return SwingUtilities::invokeLater;
  }
}
