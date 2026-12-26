package autoppt.app.dialogs;

import autoppt.app.editor.PasteAsker;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.Lines;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.Optional;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

/**
 * "Paste several items" (frontend-components TextEditor): the note on how the text is split above
 * one box for all the items, and Cancel and Add. Add is the default button; in the box Enter stays
 * a line break, since the box takes the key first. Escape and the close button cancel. Added
 * 2026-12-25, u4-service-builder code-generation, Step 20 feedback 10-11.
 */
public final class PasteItemsDialog implements PasteAsker {

  private final UiText text;

  public PasteItemsDialog(UiText text) {
    this.text = text;
  }

  @Override
  public Optional<String> ask(Component parent) {
    @SuppressWarnings("unchecked")
    Optional<String>[] result = new Optional[] {Optional.empty()};
    JDialog[] holder = new JDialog[1];
    Runnable cancel = () -> holder[0].dispose();
    JDialog dialog =
        Dialogs.modal(
            SwingUtilities.getWindowAncestor(parent), "paste", text.get("paste.title"), cancel);
    holder[0] = dialog;
    JTextArea note = Lines.line("paste.note");
    note.setText(text.get("paste.note"));
    JTextArea pasted = new JTextArea(12, 40);
    pasted.setName("paste.text");
    pasted.getAccessibleContext().setAccessibleName(text.get("paste.title"));
    pasted.getAccessibleContext().setAccessibleDescription(text.get("paste.note"));
    pasted.setLineWrap(true);
    pasted.setWrapStyleWord(true);
    FieldUndo.install(pasted);
    JScrollPane scroll = new JScrollPane(pasted);
    scroll.setName("paste.scroll");
    JPanel content = new JPanel(new BorderLayout(0, 8));
    content.add(note, BorderLayout.NORTH);
    content.add(scroll, BorderLayout.CENTER);
    JButton add =
        Dialogs.button(
            "paste.add",
            text.get("paste.add"),
            () -> {
              result[0] = Optional.of(pasted.getText());
              dialog.dispose();
            });
    JButton no = Dialogs.button("paste.cancel", text.get("confirm.cancel"), cancel);
    Dialogs.finish(
        dialog, content, Dialogs.buttons(no, add), add, cancel, pasted, new Dimension(520, 380));
    dialog.setVisible(true);
    return result[0];
  }
}
