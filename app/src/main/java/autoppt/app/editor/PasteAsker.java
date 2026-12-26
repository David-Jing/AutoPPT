package autoppt.app.editor;

import java.awt.Component;
import java.util.Optional;

/**
 * Asks for the text of "Paste several…" (frontend-components TextEditor): a small dialog with one
 * box for all the items, built with the other dialogs. The editor splits what it returns with
 * {@link PastedItems}. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback
 * 10-11.
 */
@FunctionalInterface
public interface PasteAsker {

  /** The text as pasted or typed, or empty when the user cancelled. */
  Optional<String> ask(Component parent);
}
