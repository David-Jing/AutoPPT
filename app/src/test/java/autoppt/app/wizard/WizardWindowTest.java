package autoppt.app.wizard;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UndoKeys;
import java.awt.event.ActionEvent;
import javax.swing.JComponent;
import javax.swing.JTextField;
import org.junit.jupiter.api.Test;

/** The wizard's name field, with no window. */
class WizardWindowTest {

  private static void undo(JTextField field) {
    Object name = field.getInputMap(JComponent.WHEN_FOCUSED).get(UndoKeys.platform().undo());
    assertThat(name).isEqualTo("autoppt.undo");
    field.getActionMap().get(name).actionPerformed(new ActionEvent(field, 0, ""));
  }

  @Test
  void theNameFieldUndoesItsTypingButNotTheNameTheAppWrote() throws Exception {
    JTextField name = WizardWindow.nameField();
    assertThat(name.getName()).isEqualTo("wizard.name");
    WizardWindow.showName(name, "Grace");
    name.getDocument().insertString(name.getDocument().getLength(), " Lee", null);

    undo(name);
    assertThat(name.getText()).isEqualTo("Grace");
    undo(name);
    assertThat(name.getText()).isEqualTo("Grace");
  }
}
