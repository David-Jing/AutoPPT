package autoppt.app.editor;

import java.awt.Component;
import java.util.Optional;

/**
 * Asks for the text of "Edit all…": a small dialog with one box for all the items, built with the
 * other dialogs. The editor fills it with {@link PastedItems#join} and splits what it returns with
 * {@link PastedItems#split}. The box opens filled.
 */
@FunctionalInterface
public interface PasteAsker {

  /** The text of the box, which opens holding {@code current}, or empty when the user cancelled. */
  Optional<String> ask(Component parent, String current);
}
