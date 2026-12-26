package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import java.awt.AWTKeyStroke;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Set;
import javax.swing.JTextArea;
import org.junit.jupiter.api.Test;

/**
 * The text box of "Paste several items", built with no window (functional-spec R36). Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12; written before the code.
 */
class PasteItemsDialogTest {

  @Test
  void tabAndShiftTabMoveTheFocusSoATabIsNeverTyped() {
    JTextArea box = PasteItemsDialog.box(new UiText());

    Set<AWTKeyStroke> forward =
        box.getFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS);
    Set<AWTKeyStroke> backward =
        box.getFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS);

    assertThat(forward).containsExactly(AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, 0));
    assertThat(backward)
        .containsExactly(AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK));
  }
}
