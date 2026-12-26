package autoppt.app.cover;

import autoppt.app.ui.OrderedFocus;
import autoppt.app.ui.StatusLine;
import autoppt.app.ui.UiText;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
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
 *
 * <p>It is application modal and belongs to the dialog showing on top of the window, so it can be
 * used while Settings or another modal dialog is open, and it takes the theme in use each time it
 * shows. Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
 */
public final class ConnectionCover {

  /** Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  static final Dialog.ModalityType MODALITY = Dialog.ModalityType.APPLICATION_MODAL;

  private final CoverViewModel model;
  private final UiText text;
  private final StatusLine message = new StatusLine("cover.message");
  private final JButton tryAgain;
  private final JButton quit;
  private boolean covering;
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
    if (covering || over == null) {
      return;
    }
    covering = true;
    focusBefore = KeyboardFocusManager.getCurrentKeyboardFocusManager().getFocusOwner();
    // Shown from a later event: a modal dialog's setVisible waits until it is hidden, and a dialog
    // that closes in this event, as the full download does when the connection is lost, is then not
    // chosen as the owner (Changed 2026-12-25, u4-service-builder code-generation, Step 20 review
    // fixes).
    SwingUtilities.invokeLater(() -> show(over));
  }

  /** Changed 2026-12-25, u4-service-builder code-generation, Step 20 review fixes. */
  private void show(JFrame over) {
    if (!covering || dialog != null) {
      return;
    }
    Window owner =
        topmost(
            (Window) over,
            window -> List.of(window.getOwnedWindows()),
            ConnectionCover::showingModal);
    JDialog layer = new JDialog(owner, text.get("app.title"), MODALITY);
    layer.setName("cover");
    layer.setUndecorated(true);
    layer.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
    layer.addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosed(WindowEvent event) {
            // Closed with its owner, not by uncover(): shown again over the window there is now.
            if (dialog == layer) {
              dialog = null;
              show(over);
            }
          }
        });
    layer.getContentPane().add(content());
    layer.setFocusTraversalPolicy(new OrderedFocus(List.of(tryAgain, quit)));
    layer.getRootPane().setDefaultButton(tryAgain);
    layer.setBounds(over.getBounds());
    dialog = layer;
    tryAgain.requestFocusInWindow();
    layer.setVisible(true);
  }

  /**
   * The cover's message and buttons, in the theme in use now: they are kept from one cover to the
   * next, and a theme switch does not reach them between. Added 2026-12-25, u4-service-builder
   * code-generation, Step 20 review fixes.
   */
  JPanel content() {
    JPanel panel = new JPanel(new BorderLayout(0, 12));
    panel.setBorder(BorderFactory.createEmptyBorder(24, 24, 24, 24));
    panel.add(message, BorderLayout.CENTER);
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    buttons.add(tryAgain);
    buttons.add(quit);
    panel.add(buttons, BorderLayout.SOUTH);
    SwingUtilities.updateComponentTreeUI(panel);
    return panel;
  }

  /**
   * The window the cover belongs to: {@code window}, or the showing modal dialog on top of it, the
   * one made last where there are several. Built apart from the windows so it can be tested with
   * none. Added 2026-12-25, u4-service-builder code-generation, Step 20 review fixes.
   */
  static <W> W topmost(
      W window,
      Function<? super W, ? extends List<? extends W>> owned,
      Predicate<? super W> showingModal) {
    W top = window;
    while (true) {
      W next = null;
      for (W child : owned.apply(top)) {
        if (showingModal.test(child)) {
          next = child;
        }
      }
      if (next == null) {
        return top;
      }
      top = next;
    }
  }

  private static boolean showingModal(Window window) {
    return window instanceof Dialog shown && shown.isShowing() && shown.isModal();
  }

  private void uncover() {
    if (!covering) {
      return;
    }
    covering = false;
    if (dialog != null) {
      JDialog layer = dialog;
      dialog = null;
      layer.setVisible(false);
      layer.dispose();
    }
    Component previous = focusBefore;
    focusBefore = null;
    if (previous != null) {
      SwingUtilities.invokeLater(previous::requestFocusInWindow);
    }
  }
}
