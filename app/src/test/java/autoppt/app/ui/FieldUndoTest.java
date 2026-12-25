package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.formdev.flatlaf.util.SystemInfo;
import java.awt.GraphicsEnvironment;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import javax.swing.Action;
import javax.swing.JComponent;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.text.BadLocationException;
import org.junit.jupiter.api.Test;

/**
 * Undo and redo in one text field, run headless through the field's own key bindings. Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback. Written after the code.
 */
class FieldUndoTest {

  private static final UndoKeys KEYS = UndoKeys.of(InputEvent.CTRL_DOWN_MASK, false);

  private final JTextField field = new JTextField();

  FieldUndoTest() {
    FieldUndo.install(field, KEYS);
  }

  private void type(String typed) throws BadLocationException {
    field.getDocument().insertString(field.getDocument().getLength(), typed, null);
  }

  private void press(KeyStroke key) {
    Object name = field.getInputMap(JComponent.WHEN_FOCUSED).get(key);
    field.getActionMap().get(name).actionPerformed(new ActionEvent(field, 0, ""));
  }

  private static Action action(JTextField field, KeyStroke key) {
    return field.getActionMap().get(field.getInputMap(JComponent.WHEN_FOCUSED).get(key));
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. */
  @Test
  void aPassingOnFieldTakesTheKeysOnlyWhileItHasSomethingToUndoOrRedo() throws Exception {
    UndoKeys mac = UndoKeys.of(InputEvent.META_DOWN_MASK, true);
    JTextField search = new JTextField();
    FieldUndo.installPassingOn(search, mac);
    Action undo = action(search, mac.undo());
    Action redo = action(search, mac.redo().getFirst());
    assertThat(undo.isEnabled()).isFalse();
    assertThat(redo.isEnabled()).isFalse();

    // The step typed last is still open here; asking closes it.
    search.getDocument().insertString(0, "am", null);
    assertThat(undo.isEnabled()).isTrue();
    assertThat(redo.isEnabled()).isFalse();

    undo.actionPerformed(new ActionEvent(search, 0, ""));
    assertThat(search.getText()).isEmpty();
    assertThat(undo.isEnabled()).isFalse();
    assertThat(redo.isEnabled()).isTrue();

    redo.actionPerformed(new ActionEvent(search, 0, ""));
    assertThat(search.getText()).isEqualTo("am");
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. */
  @Test
  void onceForgottenAPassingOnFieldLetsTheUndoKeyGoOnToTheWindow() throws Exception {
    UndoKeys mac = UndoKeys.of(InputEvent.META_DOWN_MASK, true);
    JTextField search = new JTextField();
    FieldUndo.installPassingOn(search, mac);
    search.getDocument().insertString(0, "Amazing Grace", null);
    assertThat(action(search, mac.undo()).isEnabled()).isTrue();

    FieldUndo.forget(search);

    assertThat(action(search, mac.undo()).isEnabled()).isFalse();
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2. */
  @Test
  void anyOtherFieldKeepsTheKeysWithNothingToUndoOrRedo() {
    assertThat(action(field, KEYS.undo()).isEnabled()).isTrue();
    assertThat(action(field, KEYS.redo().getFirst()).isEnabled()).isTrue();
  }

  @Test
  void theKeysAreTheShortcutKeyWithZAndCtrlYOnlyOffTheMac() {
    UndoKeys mac = UndoKeys.of(InputEvent.META_DOWN_MASK, true);
    KeyStroke shiftZ =
        KeyStroke.getKeyStroke(
            KeyEvent.VK_Z, InputEvent.META_DOWN_MASK | InputEvent.SHIFT_DOWN_MASK);

    assertThat(mac.undo())
        .isEqualTo(KeyStroke.getKeyStroke(KeyEvent.VK_Z, InputEvent.META_DOWN_MASK));
    assertThat(mac.redo()).containsExactly(shiftZ);
    assertThat(KEYS.redo())
        .hasSize(2)
        .contains(KeyStroke.getKeyStroke(KeyEvent.VK_Y, InputEvent.CTRL_DOWN_MASK));
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 3. */
  @Test
  void withNoScreenThisComputersKeysAreTheOnesItsPlatformWouldGive() {
    int mask = SystemInfo.isMacOS ? InputEvent.META_DOWN_MASK : InputEvent.CTRL_DOWN_MASK;

    assertThat(GraphicsEnvironment.isHeadless()).isTrue();
    assertThat(UndoKeys.platform()).isEqualTo(UndoKeys.of(mask, SystemInfo.isMacOS));
  }

  @Test
  void typingIsUndoneAndRedoneAndWithNothingLeftTheKeyDoesNothing() throws Exception {
    type("a");
    type("b");

    press(KEYS.undo());
    assertThat(field.getText()).isEqualTo("a");
    press(KEYS.undo());
    press(KEYS.undo());
    assertThat(field.getText()).isEmpty();
    for (KeyStroke redo : KEYS.redo()) {
      press(redo);
    }
    assertThat(field.getText()).isEqualTo("ab");
  }

  @Test
  void theChangesOfOneEventAreOneStep() throws Exception {
    SwingUtilities.invokeAndWait(() -> field.setText("plain"));
    SwingUtilities.invokeAndWait(() -> field.setText("**plain**"));

    press(KEYS.undo());

    assertThat(field.getText()).isEqualTo("plain");
  }

  @Test
  void forgettingDropsTheHistory() throws Exception {
    type("typed");
    field.setText("written by the app");
    FieldUndo.forget(field);

    press(KEYS.undo());

    assertThat(field.getText()).isEqualTo("written by the app");
  }

  @Test
  void aRewriteThatLeavesTheTextKeepsTheHistoryAndIsNotAStep() throws Exception {
    type("am");

    FieldUndo.unrecorded(
        field,
        () -> {
          field.setText("");
          field.setText("am");
          FieldUndo.forget(field);
        });
    press(KEYS.undo());

    assertThat(field.getText()).isEmpty();
  }

  @Test
  void onlyTheLast50StepsAreKept() throws Exception {
    for (int i = 0; i < 51; i++) {
      type("x");
    }

    for (int i = 0; i < 60; i++) {
      press(KEYS.undo());
    }

    assertThat(field.getText()).isEqualTo("x");
  }
}
