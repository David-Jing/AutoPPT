package autoppt.app.editor;

import java.awt.Component;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * What the hymn editor asks the operator in a dialog (U5 frontend-components HymnConfirmDialog,
 * NewHymnDialog). Each dialog gives the focus back to the control that opened it (R18). Added
 * 2026-12-30, u5-hymns-and-sharing code-generation, Step 15.
 */
public interface HymnAsker {

  /** The six confirmations; the last one is Settings'. */
  enum Question {
    SAVE,
    DISCARD_EDIT,
    DISCARD_NEW,
    DELETE,
    CHOOSE_ANOTHER,
    RELOAD_ALL
  }

  /** What Add hymn gives back: the title without spaces at its ends, and the lyrics as typed. */
  record NewHymn(String title, String lyrics) {}

  /** Asks and waits; true only when the action's button was chosen. */
  boolean confirm(Component opener, Question question, String title);

  /** The New hymn dialog; nothing when it was cancelled. */
  Optional<NewHymn> newHymn(Component opener, OptionalInt titleMost);
}
