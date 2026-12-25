package autoppt.app.error;

import autoppt.core.errors.ErrorModel;
import java.util.Objects;

/**
 * The error dialog (functional-spec R28, frontend-components ErrorDialog M5), with no Swing in it.
 * Added 2026-12-25, u4-service-builder code-generation, Step 15.
 *
 * <p>It shows a problem from {@link ErrorModel}: the plain summary with its warning sign and the
 * line saying what to try. Copy details for support puts the support text (R26) on the clipboard,
 * Open log folder opens the logs folder, and OK (the default, and Escape) closes the dialog.
 */
public final class ErrorViewModel {

  /** What the dialog shows. */
  public record State(String summary, String whatToTry) {}

  /** The dialog, told on the Swing thread. */
  public interface Listener {
    /** Put the text on the clipboard. */
    void copy(String text);

    void openLogFolder();

    void close();
  }

  private final ErrorModel.Problem problem;
  private final String supportText;
  private final Listener listener;

  /** The dialog for one problem and the support text built for it. */
  public ErrorViewModel(ErrorModel.Problem problem, String supportText, Listener listener) {
    this.problem = Objects.requireNonNull(problem, "problem");
    this.supportText = Objects.requireNonNull(supportText, "supportText");
    this.listener = Objects.requireNonNull(listener, "listener");
  }

  public State state() {
    return new State(problem.summary(), problem.whatToTry());
  }

  public void copySupportDetails() {
    listener.copy(supportText);
  }

  public void openLogFolder() {
    listener.openLogFolder();
  }

  /** OK, or Escape. */
  public void ok() {
    listener.close();
  }
}
