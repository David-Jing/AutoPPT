package autoppt.app.dialogs;

import autoppt.app.editor.EditorParts;
import autoppt.app.editor.PasteAsker;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.Lines;
import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.UiText;
import java.awt.AWTKeyStroke;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * "Edit all items" (frontend-components TextEditor): the note on how the text is split above one
 * box holding all the items, and Cancel and Done. Done is the default button; in the box Enter
 * stays a line break, since the box takes the key first. Escape and the close button cancel. Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11. In the box Tab moves to
 * the buttons and Shift+Tab back (Changed 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 12). Tab reaches Done first (Changed 2026-12-25, u4-service-builder code-generation,
 * Step 20 review fixes). The box opens filled with the items (Changed 2026-12-26,
 * u4-service-builder code-generation, Step 20 feedback 15-20: it was "Paste several items", empty,
 * with Add). A grey note under the box says that a blank line starts a new item (Changed
 * 2026-12-26, u4-service-builder code-generation, review-03 answers).
 */
public final class PasteItemsDialog implements PasteAsker {

  private final UiText text;

  public PasteItemsDialog(UiText text) {
    this.text = text;
  }

  @Override
  public Optional<String> ask(Component parent, String current) {
    @SuppressWarnings("unchecked")
    Optional<String>[] result = new Optional[] {Optional.empty()};
    JDialog[] holder = new JDialog[1];
    Runnable cancel = () -> holder[0].dispose();
    JDialog dialog =
        Dialogs.modal(
            SwingUtilities.getWindowAncestor(parent), "paste", text.get("paste.title"), cancel);
    holder[0] = dialog;
    JTextArea pasted = box(text, current);
    JPanel content = content(text, pasted);
    JButton add =
        Dialogs.button(
            "paste.add",
            text.get("paste.add"),
            () -> {
              result[0] = Optional.of(pasted.getText());
              dialog.dispose();
            });
    JButton no = Dialogs.button("paste.cancel", text.get("confirm.cancel"), cancel);
    // 480 by 360 (R36; Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback
    // 12).
    Dialogs.finish(
        dialog, content, Dialogs.buttons(no, add), add, cancel, pasted, new Dimension(480, 360));
    dialog.setFocusTraversalPolicy(focusOrder(pasted, add, no));
    dialog.setVisible(true);
    return result[0];
  }

  /**
   * What is above the buttons: the note on how the text is split, the box in its scroll pane, and
   * under the box a grey note, spaced as the editors' notes under fields are. Built apart from the
   * dialog so it can be tested with no window. Changed 2026-12-26, u4-service-builder
   * code-generation, review-03 answers.
   */
  static JPanel content(UiText text, JTextArea pasted) {
    JTextArea note = Lines.line("paste.note");
    note.setText(text.get("paste.note"));
    JScrollPane scroll = new JScrollPane(pasted);
    scroll.setName("paste.scroll");
    // Added 2026-12-26, u4-service-builder code-generation, Step 20 feedback 21.
    scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
    JPanel middle = new JPanel(new BorderLayout(0, 4));
    middle.add(scroll, BorderLayout.CENTER);
    middle.add(EditorParts.emptyNote(text, "paste.blankLineNote"), BorderLayout.SOUTH);
    JPanel content = new JPanel(new BorderLayout(0, 8));
    content.add(note, BorderLayout.NORTH);
    content.add(middle, BorderLayout.CENTER);
    return content;
  }

  /**
   * Tab goes from the box to Add, then Cancel, and Shift+Tab goes back (frontend-components
   * PasteSeveralDialog). Added 2026-12-25, u4-service-builder code-generation, Step 20 review
   * fixes.
   */
  static OrderedFocus focusOrder(Component box, Component add, Component cancel) {
    return new OrderedFocus(List.of(box, add, cancel));
  }

  /**
   * The box for all the items. Tab and Shift+Tab move the focus, as in a field, so a tab character
   * is never typed (R36). Built apart from the dialog so it can be tested with no window. Added
   * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 12. It opens holding {@code
   * current}, shown from the top; undo never goes back past that (Changed 2026-12-26,
   * u4-service-builder code-generation, Step 20 feedback 15-20).
   */
  static JTextArea box(UiText text, String current) {
    JTextArea pasted = new JTextArea(12, 40);
    // Filled before the undo history starts.
    pasted.setText(current);
    pasted.setCaretPosition(0);
    pasted.setName("paste.text");
    pasted.getAccessibleContext().setAccessibleName(text.get("paste.title"));
    pasted.getAccessibleContext().setAccessibleDescription(text.get("paste.note"));
    pasted.setLineWrap(true);
    pasted.setWrapStyleWord(true);
    pasted.setFocusTraversalKeys(
        KeyboardFocusManager.FORWARD_TRAVERSAL_KEYS,
        Set.of(AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, 0)));
    pasted.setFocusTraversalKeys(
        KeyboardFocusManager.BACKWARD_TRAVERSAL_KEYS,
        Set.of(AWTKeyStroke.getAWTKeyStroke(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK)));
    FieldUndo.install(pasted);
    return pasted;
  }
}
