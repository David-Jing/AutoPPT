package autoppt.app.dialogs;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.UiText;
import java.awt.AWTKeyStroke;
import java.awt.BorderLayout;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import org.junit.jupiter.api.Test;

/**
 * The text box of "Edit all items", built with no window (functional-spec R36). Added 2026-12-25,
 * u4-service-builder code-generation, Step 20 feedback 12; written before the code. Changed
 * 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20.
 */
class PasteItemsDialogTest {

  @Test
  void tabAndShiftTabMoveTheFocusSoATabIsNeverTyped() {
    JTextArea box = PasteItemsDialog.box(new UiText(), "");

    Set<AWTKeyStroke> forward =
        box.getFocusTraversalKeys(KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS);
    Set<AWTKeyStroke> backward =
        box.getFocusTraversalKeys(KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS);

    assertThat(forward).containsExactly(AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, 0));
    assertThat(backward)
        .containsExactly(AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK));
  }

  /** Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 15-20. */
  @Test
  void theBoxOpensHoldingTheItemsShownFromTheTop() {
    JTextArea box = PasteItemsDialog.box(new UiText(), "Choir\n\nTea");

    assertThat(box.getText()).isEqualTo("Choir\n\nTea");
    assertThat(box.getCaretPosition()).isZero();
    assertThat(box.getAccessibleContext().getAccessibleName()).isEqualTo("Edit all items");
  }

  /** Changed 2026-12-26, u4-service-builder code-generation, review-03 answers. */
  @Test
  void aGreyNoteUnderTheBoxSaysABlankLineStartsANewItem() {
    UiText text = new UiText();
    JTextArea box = PasteItemsDialog.box(text, "Choir");

    JPanel content = PasteItemsDialog.content(text, box);

    BorderLayout outer = (BorderLayout) content.getLayout();
    JPanel middle = (JPanel) outer.getLayoutComponent(BorderLayout.CENTER);
    BorderLayout inner = (BorderLayout) middle.getLayout();
    JScrollPane scroll = (JScrollPane) inner.getLayoutComponent(BorderLayout.CENTER);
    assertThat(scroll.getViewport().getView()).isSameAs(box);
    JTextArea note = (JTextArea) inner.getLayoutComponent(BorderLayout.SOUTH);
    assertThat(note.getName()).isEqualTo("paste.blankLineNote");
    assertThat(note.getText()).isEqualTo("A blank line starts a new item.");
    assertThat(note.isVisible()).isTrue();
  }

  /** A button that counts as on screen, as the focus order needs. */
  private static JButton onScreen(String name) {
    return new JButton(name) {
      private static final long serialVersionUID = 1L;

      @Override
      public boolean isShowing() {
        return true;
      }
    };
  }

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  @Test
  void tabGoesFromTheBoxToAddThenCancelAndShiftTabGoesBack() {
    JButton box = onScreen("box");
    JButton add = onScreen("add");
    JButton cancel = onScreen("cancel");

    OrderedFocus order = PasteItemsDialog.focusOrder(box, add, cancel);

    assertThat(order.getDefaultComponent(null)).isSameAs(box);
    assertThat(order.getComponentAfter(null, box)).isSameAs(add);
    assertThat(order.getComponentAfter(null, add)).isSameAs(cancel);
    assertThat(order.getComponentAfter(null, cancel)).isSameAs(box);
    assertThat(order.getComponentBefore(null, box)).isSameAs(cancel);
    assertThat(order.getComponentBefore(null, cancel)).isSameAs(add);
    assertThat(order.getComponentBefore(null, add)).isSameAs(box);
  }
}
