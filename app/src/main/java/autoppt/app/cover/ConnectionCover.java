package autoppt.app.cover;

import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.KeyboardFocusManager;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;

/**
 * The connection cover (mockup M2d; frontend-components ConnectionCover): a modal layer over the
 * whole window, so nothing behind it takes input. Try again is the default button with the focus,
 * and Escape does nothing. When it closes, the focus returns to the control that had it before.
 * Built and used on the Swing thread only; it shows what {@link CoverViewModel} says, its ⚠ as the
 * warning icon. Changed 2026-12-25, u4-service-builder code-generation, Step 20 feedback 2.
 */
public final class ConnectionCover {

  private final CoverViewModel model;
  private final UiText text;
  private final StatusLine message = new StatusLine("cover.message");
  private final JButton tryAgain;
  private final JButton quit;
  private JDialog dialog;
  private Component focusBefore;

  public ConnectionCover(CoverViewModel model, UiText text) {
    this.model = model;
    this.text = text;
    tryAgain = new JButton(text.get("button.tryAgain"));
    tryAgain.setName("cover.tryAgain");
    tryAgain.addActionListener(event -> model.tryAgain());
    quit = new JButton(text.get("button.quit"));
    quit.setName("cover.quit");
    quit.addActionListener(event -> model.quit());
  }

  /** Shows or hides the cover over the window, as the state says. */
  public void render(CoverViewModel.State state, JFrame over) {
    message.show(state.message());
    tryAgain.setEnabled(state.tryAgainEnabled());
    if (state.shown() == CoverViewModel.Shown.COVERED) {
      cover(over);
    } else {
      uncover();
    }
  }

  private void cover(JFrame over) {
    if (dialog != null || over == null) {
      return;
    }
    focusBefore = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
    JDialog layer = new JDialog(over, text.get("app.title"), Dialog.ModalityType.DOCUMENT_MODAL);
    layer.setName("cover");
    layer.setUndecorated(true);
    layer.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    JPanel panel = new JPanel(new BorderLayout(0, 12));
    panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
    panel.add(message, BorderLayout.CENTER);
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    buttons.add(tryAgain);
    buttons.add(quit);
    panel.add(buttons, BorderLayout.SOUTH);
    layer.getContentPane().add(panel);
    layer.setFocusTraversalPolicy(new OrderedFocus(List.of(tryAgain, quit)));
    layer.getRootPane().setDefaultButton(tryAgain);
    layer.setBounds(over.getBounds());
    dialog = layer;
    // A modal dialog's setVisible waits until it is hidden, so it is shown from a later event.
    SwingUtilities.invokeLater(
        () -> {
          if (dialog == layer) {
            tryAgain.requestFocusInWindow();
            layer.setVisible(true);
          }
        });
  }

  private void uncover() {
    if (dialog == null) {
      return;
    }
    JDialog layer = dialog;
    dialog = null;
    layer.setVisible(false);
    layer.dispose();
    Component previous = focusBefore;
    focusBefore = null;
    if (previous != null) {
      SwingUtilities.invokeLater(previous::requestFocusInWindow);
    }
  }
}
