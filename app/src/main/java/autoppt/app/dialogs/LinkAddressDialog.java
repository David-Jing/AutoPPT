package autoppt.app.dialogs;

import autoppt.app.editor.AddressAsker;
import autoppt.app.editor.LinkAddress;
import autoppt.app.ui.FieldUndo;
import autoppt.app.ui.Lines;
import autoppt.app.ui.UiText;
import java.awt.Component;
import java.awt.Dimension;
import java.util.Optional;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

/**
 * The Link button's small dialog (frontend-components TextEditor, security-design S5): "Web
 * address", OK the default, Escape cancels. The address is checked by {@link LinkAddress}: a
 * refused one shows "This isn't a web address." and the dialog stays open; an empty one writes
 * nothing. Added 2026-12-25, u4-service-builder code-generation, Step 17. The field has its own
 * undo (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes).
 */
public final class LinkAddressDialog implements AddressAsker {

  private final UiText text;
  private final LinkAddress link;

  public LinkAddressDialog(UiText text) {
    this.text = text;
    this.link = new LinkAddress(text);
  }

  @Override
  public Optional<String> ask(Component parent) {
    @SuppressWarnings("unchecked")
    Optional<String>[] result = new Optional[] {Optional.empty()};
    JDialog[] holder = new JDialog[1];
    Runnable cancel = () -> holder[0].dispose();
    JDialog dialog =
        Dialogs.modal(
            SwingUtilities.getWindowAncestor(parent), "link", text.get("link.title"), cancel);
    holder[0] = dialog;
    JTextField address = addressField();
    JLabel label = new JLabel(text.get("link.address"));
    label.setLabelFor(address);
    JTextArea problem = Lines.line("link.problem");
    problem.setVisible(false);
    JPanel content = new JPanel();
    content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
    label.setAlignmentX(Component.LEFT_ALIGNMENT);
    address.setAlignmentX(Component.LEFT_ALIGNMENT);
    problem.setAlignmentX(Component.LEFT_ALIGNMENT);
    address.setMaximumSize(new Dimension(Integer.MAX_VALUE, address.getPreferredSize().height));
    content.add(label);
    content.add(address);
    content.add(problem);
    JButton ok =
        Dialogs.button(
            "link.ok",
            text.get("button.ok"),
            () -> {
              LinkAddress.Checked checked = link.check(address.getText());
              if (!checked.problem().isEmpty()) {
                Lines.show(problem, checked.problem());
                address.requestFocusInWindow();
                return;
              }
              result[0] = checked.address();
              dialog.dispose();
            });
    Dialogs.finish(
        dialog, content, Dialogs.buttons(ok), ok, cancel, address, new Dimension(420, 170));
    dialog.setVisible(true);
    return result[0];
  }

  /**
   * The address field, with its own undo and redo. Built apart from the dialog so it can be tested
   * with no window. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  static JTextField addressField() {
    JTextField address = new JTextField(32);
    address.setName("link.address");
    FieldUndo.install(address);
    return address;
  }
}
