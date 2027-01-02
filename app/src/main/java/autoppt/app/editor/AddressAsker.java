package autoppt.app.editor;

import java.awt.Component;
import java.util.Optional;

/**
 * Asks for a web address for the Link button ("Web address" in a small dialog, OK the default,
 * Escape cancels). The dialog itself is built with the other dialogs; it checks the address with
 * {@link LinkAddress} and returns only an accepted one.
 */
@FunctionalInterface
public interface AddressAsker {

  /** The accepted address, or empty when the user cancelled or left it empty. */
  Optional<String> ask(Component parent);
}
