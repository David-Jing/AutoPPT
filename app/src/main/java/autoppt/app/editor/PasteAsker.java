package autoppt.app.editor;

import java.awt.Component;
import java.util.Optional;

/**
 * Asks for the text of "Edit all…" (frontend-components TextEditor): a small dialog with one box
 * for all the items, built with the other dialogs. The editor fills it with {@link
 * PastedItems#join} and splits what it returns with {@link PastedItems#split}. Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 10-11. Changed 2026-12-26,
 * u4-service-builder code-generation, Step 20 feedback 15-20: the box opens filled.
 */
@FunctionalInterface
public interface PasteAsker {

  /**
   * The text of the box, which opens holding {@code current}, or empty when the user cancelled.
   * Changed 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
   */
  Optional<String> ask(Component parent, String current);
}
