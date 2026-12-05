package autoppt.app.wizard;

import autoppt.app.wizard.WizardViewModel.SignIn;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The tab order, default button and focus target of each wizard state (frontend-components,
 * "Keyboard, focus and accessibility"), with no Swing in it, so it is tested without a display.
 * {@link WizardWindow} applies it: it moves the focus only when {@link Keyboard#focusKey} changes.
 */
final class WizardKeyboard {

  /** The wizard's focusable controls. */
  enum Control {
    BROWSE,
    DELETE_SETUP_FILE,
    NAME,
    SIGN_IN,
    SIGN_IN_CANCEL,
    PROGRESS,
    TRY_AGAIN,
    BACK,
    NEXT,
    FINISH
  }

  /**
   * One state's keyboard.
   *
   * @param focusTarget the control that gets the focus when the key changes; empty to move none
   * @param focusKey changes exactly when the focus should be moved again
   */
  record Keyboard(
      List<Control> order,
      Optional<Control> defaultButton,
      Optional<Control> focusTarget,
      String focusKey) {
    Keyboard {
      order = List.copyOf(order);
      Objects.requireNonNull(defaultButton, "defaultButton");
      Objects.requireNonNull(focusTarget, "focusTarget");
      Objects.requireNonNull(focusKey, "focusKey");
    }
  }

  /** Says which control to focus as states arrive: only when the focus key changes. */
  static final class FocusMover {
    private String key = "";

    /** The control to focus for this state, or empty to leave the focus where it is. */
    Optional<Control> next(Keyboard keyboard) {
      if (keyboard.focusKey().equals(key)) {
        return Optional.empty();
      }
      key = keyboard.focusKey();
      return keyboard.focusTarget();
    }

    /** The window was shown again: the next state moves the focus. */
    void reset() {
      key = "";
    }
  }

  private WizardKeyboard() {}

  static Keyboard of(WizardViewModel.State state) {
    return switch (state.step()) {
      case 1 -> setupStep(state);
      case 2 ->
          new Keyboard(
              List.of(Control.NAME, Control.BACK, Control.NEXT),
              Optional.of(Control.NEXT),
              Optional.of(Control.NAME),
              "2");
      case 3 -> signInStep(state);
      default -> libraryStep(state);
    };
  }

  /**
   * Step 1: Browse is off while the saved data loads and while a setup file is checked, so no focus
   * is moved then; the key holds that state and whether Next is on, so the focus returns to Browse
   * when each of those ends (review R8-05).
   */
  private static Keyboard setupStep(WizardViewModel.State state) {
    boolean busy = !state.browseEnabled();
    return new Keyboard(
        List.of(Control.BROWSE, Control.DELETE_SETUP_FILE, Control.BACK, Control.NEXT),
        Optional.of(Control.NEXT),
        busy ? Optional.empty() : Optional.of(Control.BROWSE),
        "1-" + (busy ? "busy" : "ready") + (state.nextEnabled() ? "-next" : ""));
  }

  private static Keyboard signInStep(WizardViewModel.State state) {
    if (state.signIn() == SignIn.WAITING) {
      return new Keyboard(
          List.of(Control.SIGN_IN_CANCEL),
          Optional.empty(),
          Optional.of(Control.SIGN_IN_CANCEL),
          "3-waiting");
    }
    List<Control> order = List.of(Control.SIGN_IN, Control.BACK, Control.NEXT);
    if (state.signIn() == SignIn.SIGNED_IN) {
      return new Keyboard(order, Optional.of(Control.NEXT), Optional.of(Control.NEXT), "3-signed");
    }
    return new Keyboard(
        order, Optional.of(Control.SIGN_IN), Optional.of(Control.SIGN_IN), "3-idle");
  }

  private static Keyboard libraryStep(WizardViewModel.State state) {
    String key = "4-" + state.library();
    return switch (state.library()) {
      case DOWNLOADING ->
          new Keyboard(
              List.of(Control.PROGRESS), Optional.empty(), Optional.of(Control.PROGRESS), key);
      case FAILED -> failedDownload(state, key);
      case READY ->
          new Keyboard(
              List.of(Control.BACK, Control.FINISH),
              Optional.of(Control.FINISH),
              Optional.of(Control.FINISH),
              key);
    };
  }

  /**
   * Step 4 failed: Try again is the default with the focus; when it is hidden (a library that needs
   * a newer app) Back is the first button on, so it is the default with the focus (review R8-06).
   */
  private static Keyboard failedDownload(WizardViewModel.State state, String key) {
    if (state.tryAgainShown()) {
      return new Keyboard(
          List.of(Control.TRY_AGAIN, Control.BACK),
          Optional.of(Control.TRY_AGAIN),
          Optional.of(Control.TRY_AGAIN),
          key + "-tryAgain");
    }
    Optional<Control> back = state.backEnabled() ? Optional.of(Control.BACK) : Optional.empty();
    return new Keyboard(List.of(Control.BACK), back, back, key + "-noTryAgain");
  }
}
