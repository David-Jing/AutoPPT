package autoppt.app.wizard;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.StatusLine;
import autoppt.core.testing.U2;
import java.awt.Component;
import java.awt.Container;
import java.awt.Rectangle;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/**
 * The layout of wizard step 3 while waiting for the browser sign-in (mockup M1c): Cancel keeps its
 * own size on the waiting line's row. Built without a frame, so it runs headless: only lightweight
 * Swing components are laid out. Changed 2026-12-25, u4-service-builder code-generation, Step 20
 * feedback 2.
 */
@U2
class WizardLayoutTest {

  /** About the size of the step card in the 560 x 420 wizard window. */
  private static final int CARD_WIDTH = 544;

  private static final int CARD_HEIGHT = 290;

  private static void layOut(Container container) {
    container.doLayout();
    for (Component child : container.getComponents()) {
      if (child instanceof Container inner) {
        layOut(inner);
      }
    }
  }

  @Test
  void whileWaitingCancelKeepsItsOwnHeightOnTheWaitingLinesRow() throws Exception {
    JPanel[] card = new JPanel[1];
    JButton cancel = new JButton("Cancel");
    StatusLine waiting = new StatusLine("wizard.signInLine");
    SwingUtilities.invokeAndWait(
        () -> {
          StatusLine again = new StatusLine("wizard.againLine");
          again.show("");
          waiting.show("\u27f3 Waiting for you to sign in in your browser\u2026");
          card[0] =
              WizardWindow.signInStep(
                  again,
                  new JButton("Sign in with Google"),
                  new JLabel("(opens your web browser)"),
                  waiting,
                  cancel);
          card[0].setSize(CARD_WIDTH, CARD_HEIGHT);
          layOut(card[0]);
          // A second pass, as Swing does once the wrapping line knows its width.
          layOut(card[0]);
        });

    Rectangle button =
        SwingUtilities.convertRectangle(cancel.getParent(), cancel.getBounds(), card[0]);
    Rectangle line =
        SwingUtilities.convertRectangle(waiting.getParent(), waiting.getBounds(), card[0]);
    int preferred = cancel.getPreferredSize().height;

    assertThat(button.height).isBetween(preferred - 2, preferred + 2);
    assertThat(button.width)
        .isBetween(cancel.getPreferredSize().width - 2, cancel.getPreferredSize().width + 2);
    // On the waiting line's row: the two overlap vertically, and the row starts near the line.
    assertThat(button.y).isLessThan(line.y + line.height);
    assertThat(button.y + button.height).isGreaterThan(line.y);
    assertThat(Math.abs(button.y - line.y)).isLessThanOrEqualTo(preferred);
  }
}
