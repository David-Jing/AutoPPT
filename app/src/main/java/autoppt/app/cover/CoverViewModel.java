package autoppt.app.cover;

import autoppt.app.connection.ConnectionMonitor;
import autoppt.app.ui.UiText;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.Objects;

/**
 * The connection cover (functional-spec SM3, W5; mockup M2d), with no Swing in it. It is Hidden
 * while the connection is there and Covered when {@link ConnectionMonitor} says it is lost; it
 * clears by itself when the connection returns. Try again re-checks at once through the monitor,
 * which runs the probe off the UI thread. Every method runs on the UI thread.
 */
@Singleton
public final class CoverViewModel implements ConnectionMonitor.Listener {

  /** Hidden or Covered (SM3). */
  public enum Shown {
    HIDDEN,
    COVERED
  }

  /** What the cover shows. */
  public record State(Shown shown, String message, boolean tryAgainEnabled) {
    public State {
      Objects.requireNonNull(shown, "shown");
      Objects.requireNonNull(message, "message");
    }
  }

  /** The view, told on the UI thread. */
  public interface Listener {
    void changed(State state);

    /** Quit was chosen. */
    void quit();
  }

  private static final Listener NONE =
      new Listener() {
        @Override
        public void changed(State state) {}

        @Override
        public void quit() {}
      };

  private final ConnectionMonitor monitor;
  private final UiText text;
  private Listener listener = NONE;
  private Shown shown = Shown.HIDDEN;
  private boolean checking;

  @Inject
  public CoverViewModel(ConnectionMonitor monitor, UiText text) {
    this.monitor = monitor;
    this.text = text;
    monitor.addListener(this);
  }

  public void setListener(Listener listener) {
    this.listener = Objects.requireNonNull(listener, "listener");
  }

  /**
   * Try again stays on while the cover shows, even during a re-check: turning the focused button
   * off would make Swing move the focus to Quit (review R8-04). A press during a re-check is
   * ignored instead.
   */
  public State state() {
    return new State(shown, text.get("connection.lost"), shown == Shown.COVERED);
  }

  @Override
  public void lost() {
    shown = Shown.COVERED;
    listener.changed(state());
  }

  @Override
  public void restored() {
    checking = false;
    shown = Shown.HIDDEN;
    listener.changed(state());
  }

  @Override
  public void checked(boolean connected) {
    // The next Try again checks again; what the cover shows does not change.
    checking = false;
  }

  /** Re-checks at once (W5 step 2). Ignored while a re-check is in flight. */
  public void tryAgain() {
    if (shown != Shown.COVERED || checking) {
      return;
    }
    checking = true;
    monitor.checkNow();
  }

  /** Quit closes the app. */
  public void quit() {
    listener.quit();
  }
}
