package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UndoKeys;
import java.awt.event.ActionEvent;
import javax.swing.JComponent;
import javax.swing.JTextField;
import org.junit.jupiter.api.Test;

/**
 * The address field of the Link dialog, built with no window. Added 2026-12-25, u4-service-builder
 * code-generation, Step 20 review fixes; written before the code.
 */
class LinkAddressDialogTest {

  @Test
  void theAddressFieldUndoesItsTyping() throws Exception {
    JTextField address = LinkAddressDialog.addressField();
    assertThat(address.getName()).isEqualTo("link.address");
    address.getDocument().insertString(0, "example.org", null);

    Object name = address.getInputMap(JComponent.WHEN_FOCUSED).get(UndoKeys.platform().undo());
    assertThat(name).isEqualTo("autoppt.undo");
    address.getActionMap().get(name).actionPerformed(new ActionEvent(address, 0, ""));

    assertThat(address.getText()).isEmpty();
  }
}
