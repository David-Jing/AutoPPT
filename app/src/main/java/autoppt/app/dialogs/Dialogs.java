package autoppt.app.dialogs;

import autoppt.app.ui.OrderedFocus;
import java.awt.BorderLayout;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JRootPane;
import javax.swing.WindowConstants;

/**
 * What every dialog shares (security-design S7): a modal window over its owner, buttons with stable
 * names, the default button set with {@code JRootPane.setDefaultButton}, and Escape bound with
 * {@link OrderedFocus#onEscape}. Only FlatLaf's own colours and fonts are used. Added 2026-12-25,
 * u4-service-builder code-generation, Step 17.
 */
final class Dialogs {

  private Dialogs() {}

  /**
   * A modal dialog over {@code owner}. Its close button runs {@code onClose}, so a dialog whose
   * Escape does nothing can also refuse the close button (the progress dialog during a run).
   */
  static JDialog modal(Window owner, String name, String title, Runnable onClose) {
    JDialog dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
    dialog.setName(name);
    dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    dialog.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent event) {
            onClose.run();
          }
        });
    return dialog;
  }

  static JButton button(String name, String label, Runnable action) {
    JButton button = new JButton(label);
    button.setName(name);
    button.addActionListener(event -> action.run());
    return button;
  }

  /** A row of buttons at the right of the dialog. */
  static JPanel buttons(JComponent... parts) {
    JPanel row = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    for (JComponent part : parts) {
      row.add(part);
    }
    return row;
  }

  /**
   * Puts the content and the buttons in the dialog, sets the default button and Escape, and the
   * starting size; {@code focus} has the focus when the dialog opens.
   *
   * @param defaultButton the button Enter presses; null for none
   * @param escape what Escape does; null when Escape does nothing
   */
  static void finish(
      JDialog dialog,
      JComponent content,
      JComponent buttons,
      JButton defaultButton,
      Runnable escape,
      JComponent focus,
      Dimension size) {
    fill(dialog.getRootPane(), content, buttons, defaultButton, escape);
    place(dialog, focus, size);
  }

  /**
   * The part of {@link #finish} that needs only the root pane, so it can be built and checked with
   * no window: the content and the buttons, the default button and Escape. Added 2026-12-26,
   * u4-service-builder code-generation, review-02 answers.
   */
  static void fill(
      JRootPane root,
      JComponent content,
      JComponent buttons,
      JButton defaultButton,
      Runnable escape) {
    JPanel body = new JPanel(new BorderLayout(0, 12));
    body.setBorder(BorderFactory.createEmptyBorder(16, 16, 12, 16));
    body.add(content, BorderLayout.CENTER);
    if (buttons != null) {
      body.add(buttons, BorderLayout.SOUTH);
    }
    root.setContentPane(body);
    if (defaultButton != null) {
      root.setDefaultButton(defaultButton);
    }
    if (escape != null) {
      OrderedFocus.onEscape(root, escape);
    }
  }

  /**
   * The rest of {@link #finish}: the focus when the dialog opens, its size and its place over its
   * owner. Added 2026-12-26, u4-service-builder code-generation, review-02 answers.
   */
  static void place(JDialog dialog, JComponent focus, Dimension size) {
    if (focus != null) {
      dialog.addWindowListener(
          new WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
              focus.requestFocusInWindow();
            }
          });
    }
    dialog.setSize(size);
    dialog.setLocationRelativeTo(dialog.getOwner());
  }
}
